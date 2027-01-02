package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.auth.request.ChangePasswordRequestDto;
import com.github.yakupovdev.aituawards.model.dto.auth.request.LoginRequestDto;
import com.github.yakupovdev.aituawards.model.dto.auth.request.MicrosoftLinkRequestDto;
import com.github.yakupovdev.aituawards.model.dto.auth.response.CsrfResponseDto;
import com.github.yakupovdev.aituawards.model.dto.auth.response.LoginResponseDto;
import com.github.yakupovdev.aituawards.model.dto.auth.response.MicrosoftLinkResponseDto;
import com.github.yakupovdev.aituawards.model.enums.AuthenticationMethod;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftAuthorizationRequests;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Authentication", description = "Password sessions, CSRF and Microsoft account linking")
public class AuthController {

    private final AuthService auth;
    private final AuditLogService audit;
    private final SecurityContextLogoutHandler logoutHandler;
    private final SessionAuthenticationStrategy passwordSessionAuthenticationStrategy;
    private final SecurityContextRepository securityContexts;
    private final ObjectProvider<ClientRegistrationRepository> microsoftClients;

    @Operation(summary = "Get a CSRF token",
            description = "Keep the session cookie and send the token in the returned header on every write request.")
    @ApiResponse(responseCode = "200", description = "Session CSRF token")
    @GetMapping("/auth/csrf")
    public ResponseEntity<CsrfResponseDto> csrf(@Parameter(hidden = true) CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CsrfResponseDto(token.getHeaderName(), token.getToken()));
    }

    @Operation(summary = "Sign in using email and password",
            description = "Requires CSRF. Starts a session that may require a password change before business operations.")
    @ApiResponse(responseCode = "200", description = "Password session started")
    @ApiResponse(responseCode = "400", description = "Invalid request",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "401", description = "Invalid email or password",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "403", description = "Invalid CSRF token",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "429", description = "Too many attempts",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "500", description = "Session could not be established or recorded",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @PostMapping("/auth/login")
    public ResponseEntity<LoginResponseDto> login(@Valid @RequestBody LoginRequestDto body,
                                                 HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = auth.login(body.email(), body.password(), request.getRemoteAddr());
        passwordSessionAuthenticationStrategy.onAuthentication(authentication, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        var principal = (AppPrincipal) authentication.getPrincipal();
        try {
            securityContexts.saveContext(context, request, response);
            audit.recordLoginSuccess(principal.getUserId(), AuthenticationMethod.PASSWORD);
        } catch (RuntimeException exception) {
            logoutHandler.logout(request, response, authentication);
            throw exception;
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new LoginResponseDto(principal.isPasswordChangeRequired()));
    }

    @Operation(summary = "Change your local password", security = @SecurityRequirement(name = "sessionCookie"),
            description = "Requires CSRF and the current password. A new password must have 15 to 128 characters. "
                    + "Password sessions are revoked. Sign in again using the new password.")
    @ApiResponse(responseCode = "204", description = "Password updated")
    @ApiResponse(responseCode = "400", description = "Invalid password or new password equals current password",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "401", description = "Authentication or current password verification failed",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "403", description = "Session or CSRF token is invalid",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "404", description = "Local credentials not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "429", description = "Too many attempts",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @PostMapping("/auth/password/change")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequestDto body,
                                               @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
                                               Authentication authentication, HttpServletRequest request,
                                               HttpServletResponse response) {
        Long version = principal instanceof PasswordUserPrincipal password ? password.getCredentialVersion() : null;
        auth.changePassword(principal.getUserId(), version, body.currentPassword(), body.newPassword(), request.getRemoteAddr());
        if (version != null) {
            logoutHandler.logout(request, response, authentication);
        }
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Start linking a Microsoft account", security = @SecurityRequirement(name = "sessionCookie"),
            description = "Requires CSRF, a current password session and the permanent password. Navigate the same browser "
                    + "to the returned URL within five minutes. The Microsoft account must have the same email.")
    @ApiResponse(responseCode = "200", description = "One-time Microsoft authorization start URL")
    @ApiResponse(responseCode = "400", description = "Invalid request",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "401", description = "Authentication or current password verification failed",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "403", description = "Current password session and a valid CSRF token required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "409", description = "Microsoft is unavailable or an account is already linked",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "429", description = "Too many attempts",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @PostMapping("/auth/microsoft/link")
    public ResponseEntity<MicrosoftLinkResponseDto> linkMicrosoft(@Valid @RequestBody MicrosoftLinkRequestDto body,
                                                                  @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
                                                                  HttpServletRequest request) {
        if (!(principal instanceof PasswordUserPrincipal password) || request.getSession(false) == null) {
            throw new ForbiddenException("An active password session is required");
        }
        ClientRegistrationRepository clients = microsoftClients.getIfAvailable();
        if (clients == null || clients.findByRegistrationId("microsoft") == null) {
            throw new ConflictException("Microsoft sign-in is unavailable");
        }
        auth.confirmMicrosoftLink(password.getUserId(), password.getCredentialVersion(), body.currentPassword(),
                request.getRemoteAddr());
        String url = MicrosoftAuthorizationRequests.beginLink(request, password);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new MicrosoftLinkResponseDto(url));
    }

    @Operation(summary = "End the current session",
            description = "Requires CSRF. Fetch a fresh CSRF token before the next write request.")
    @ApiResponse(responseCode = "204", description = "Session ended")
    @ApiResponse(responseCode = "403", description = "Invalid CSRF token",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Authentication authentication, HttpServletRequest request,
                                       HttpServletResponse response) {
        try {
            if (authentication != null && authentication.isAuthenticated()
                    && authentication.getPrincipal() instanceof AppPrincipal principal) {
                audit.recordLogout(principal.getUserId());
            }
        } catch (RuntimeException exception) {
            log.error("Could not record explicit logout in the audit log ({})", exception.getClass().getSimpleName());
        } finally {
            logoutHandler.logout(request, response, authentication);
        }
        return ResponseEntity.noContent().build();
    }
}
