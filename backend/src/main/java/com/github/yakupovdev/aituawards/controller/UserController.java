package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.auth.response.TemporaryPasswordResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.ResetPasswordRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.CreateUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.processor.UserCreationProcessor;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.service.AuthService;
import com.github.yakupovdev.aituawards.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springdoc.core.annotations.ParameterObject;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(name = "Users", description = "Current profile and administrator user management")
@SecurityScheme(name = "sessionCookie", type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, paramName = "JSESSIONID",
        description = "Session cookie issued after password or Microsoft sign-in")
@SecurityRequirement(name = "sessionCookie")
public class UserController {

    private final UserService service;
    private final UserCreationProcessor creation;
    private final AuthService auth;
    private final UserMapper mapper;

    @Operation(summary = "Get current user profile",
            description = "Returns the current profile and role assignments. An active account with at least one role is required.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current user profile"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "User is disabled",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<GetMeResponseDto> getMe(
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal) {
        return ResponseEntity.ok(mapper.withPasswordChangeRequired(service.getMe(principal.getUserId()),
                principal.isPasswordChangeRequired()));
    }

    @Operation(summary = "List active users",
            description = "Global ADMIN only. Search by name or email, filter by any assignment of a role, and sort by name or creation date. "
                    + "Page defaults to 0, size to 20, and sorting to createdAt descending.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated active users"),
            @ApiResponse(responseCode = "400", description = "Invalid filter, pagination, or sort parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @GetMapping("/users")
    public ResponseEntity<PaginationResponseDto<GetUserResponseDto>> getUsers(
            @Valid @ParameterObject @ModelAttribute GetUsersRequestDto request) {
        return ResponseEntity.ok(service.getUsers(request));
    }

    @Operation(summary = "Get user by ID",
            description = "Global ADMIN only. Includes deactivated users.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User profile"),
            @ApiResponse(responseCode = "400", description = "Invalid user ID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @GetMapping("/users/{id}")
    public ResponseEntity<GetUserResponseDto> getUserById(
            @Parameter(description = "User UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(service.getUserById(id));
    }

    @Operation(summary = "Create user",
            description = "Global ADMIN only. Creates an account with distinct global or competition roles. "
                    + "Requires CSRF. Set createPassword to issue a one-time temporary password. Microsoft tenant "
                    + "and object IDs are optional and must be supplied together.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User created"),
            @ApiResponse(responseCode = "400", description = "Invalid user data",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "Competition not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Email already used",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @PostMapping("/users")
    public ResponseEntity<CreateUserResponseDto> createUser(
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
            @Valid @RequestBody CreateUserRequestDto request
    ) {
        var user = creation.createUser(request, principal.getUserId());
        var response = ResponseEntity.status(HttpStatus.CREATED);
        if (user.temporaryPassword() != null) {
            response.cacheControl(CacheControl.noStore());
        }
        return response.body(user);
    }

    @Operation(summary = "Create local credentials",
            description = "Global ADMIN only. Requires CSRF. Returns the temporary password once.")
    @ApiResponse(responseCode = "201", description = "Credentials created")
    @ApiResponse(responseCode = "400", description = "Invalid user ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "403", description = "Global ADMIN and a valid CSRF token required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "404", description = "User not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "409", description = "Credentials already exist or account cannot use passwords",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @PostMapping("/users/{id}/credentials")
    public ResponseEntity<TemporaryPasswordResponseDto> createCredentials(
            @Parameter(description = "User UUID") @PathVariable UUID id,
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(auth.createCredentials(id, principal.getUserId()));
    }

    @Operation(summary = "Reset a local password",
            description = "Global ADMIN only. Requires CSRF. Issues a new temporary password and revokes old password sessions. "
                    + "An optional request body can supply a reason for the audit entry.")
    @ApiResponse(responseCode = "200", description = "Password reset")
    @ApiResponse(responseCode = "400", description = "Invalid user ID or request body",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "403", description = "Global ADMIN and a valid CSRF token required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "404", description = "User or credentials not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "409", description = "Account cannot use passwords",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @PostMapping("/users/{id}/password/reset")
    public ResponseEntity<TemporaryPasswordResponseDto> resetPassword(
            @Parameter(description = "User UUID") @PathVariable UUID id,
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
            @RequestBody(required = false) ResetPasswordRequestDto request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(auth.resetPassword(id, principal.getUserId(), request == null ? null : request.reason()));
    }

    @Operation(summary = "Update user",
            description = "Global ADMIN only. Updates name and enabled status. Role assignments are managed separately. Email and Microsoft identity cannot be changed. "
                    + "An optional reason is recorded for each change.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User updated"),
            @ApiResponse(responseCode = "400", description = "Invalid user ID or data",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Cannot remove the last active global administrator",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @PutMapping("/users/{id}")
    public ResponseEntity<GetUserResponseDto> updateUser(
            @Parameter(description = "User UUID") @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequestDto request
    ) {
        return ResponseEntity.ok(service.updateUser(id, request));
    }

    @Operation(summary = "Deactivate user",
            description = "Global ADMIN only. Keeps the user and related history. The last active global administrator cannot be deactivated.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User deactivated"),
            @ApiResponse(responseCode = "400", description = "Invalid user ID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Cannot deactivate the last active global administrator",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @DeleteMapping("/users/{id}")
    public ResponseEntity<DeleteUserResponseDto> deleteUser(
            @Parameter(description = "User UUID") @PathVariable UUID id,
            @Parameter(description = "Optional reason stored in the audit log") @RequestParam(required = false)
            String reason) {
        return ResponseEntity.ok(service.deleteUser(id, reason));
    }
}
