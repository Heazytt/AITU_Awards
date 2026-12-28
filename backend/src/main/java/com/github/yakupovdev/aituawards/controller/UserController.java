package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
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
import org.springframework.web.bind.annotation.RestController;
import org.springdoc.core.annotations.ParameterObject;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(name = "Users", description = "Current profile and administrator user management")
@SecurityScheme(name = "sessionCookie", type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.COOKIE, paramName = "JSESSIONID",
        description = "Session cookie issued after Microsoft sign-in")
@SecurityRequirement(name = "sessionCookie")
public class UserController {

    private final UserService service;

    @Operation(summary = "Get current user profile",
            description = "Returns the current profile and role assignments. An active account with at least one role is required.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current user profile"),
            @ApiResponse(responseCode = "302", description = "Redirect to Microsoft sign-in", content = @Content),
            @ApiResponse(responseCode = "403", description = "User is disabled",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<GetMeResponseDto> getMe(
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(service.getMe(principal.getUserId()));
    }

    @Operation(summary = "List active users",
            description = "Global ADMIN only. Search by name or email, filter by any assignment of a role, and sort by name or creation date. "
                    + "Page defaults to 0, size to 20, and sorting to createdAt descending.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paginated active users"),
            @ApiResponse(responseCode = "400", description = "Invalid filter, pagination, or sort parameters",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "302", description = "Redirect to Microsoft sign-in", content = @Content),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required", content = @Content)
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
            @ApiResponse(responseCode = "302", description = "Redirect to Microsoft sign-in", content = @Content),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required", content = @Content),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @GetMapping("/users/{id}")
    public ResponseEntity<GetUserResponseDto> getUserById(
            @Parameter(description = "User UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(service.getUserById(id));
    }

    @Operation(summary = "Create user",
            description = "Global ADMIN only. Creates an account with distinct global or competition roles. Microsoft identity is linked on first sign-in.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User created"),
            @ApiResponse(responseCode = "400", description = "Invalid user data",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "302", description = "Redirect to Microsoft sign-in", content = @Content),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required", content = @Content),
            @ApiResponse(responseCode = "404", description = "Competition not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Email already used",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @PostMapping("/users")
    public ResponseEntity<GetUserResponseDto> createUser(
            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateUserRequestDto request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createUser(request, principal.getUserId()));
    }

    @Operation(summary = "Update user",
            description = "Global ADMIN only. Updates name and enabled status. Role assignments are managed separately. Email and Microsoft identity cannot be changed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User updated"),
            @ApiResponse(responseCode = "400", description = "Invalid user ID or data",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "302", description = "Redirect to Microsoft sign-in", content = @Content),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required", content = @Content),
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
            @ApiResponse(responseCode = "302", description = "Redirect to Microsoft sign-in", content = @Content),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required", content = @Content),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Cannot deactivate the last active global administrator",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @DeleteMapping("/users/{id}")
    public ResponseEntity<DeleteUserResponseDto> deleteUser(
            @Parameter(description = "User UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(service.deleteUser(id));
    }
}
