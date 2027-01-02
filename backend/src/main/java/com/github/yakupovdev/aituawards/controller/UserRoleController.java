package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.mapper.UserRoleMapper;
import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserRoleResponseDto;
import com.github.yakupovdev.aituawards.processor.UserRoleProcessor;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/users/{id}/roles")
@RequiredArgsConstructor
@Tag(name = "User roles", description = "User role assignment management for global administrators")
@SecurityRequirement(name = "sessionCookie")
public class UserRoleController {

    private final UserRoleProcessor processor;
    private final UserRoleMapper mapper;

    @Operation(summary = "List user role assignments",
            description = "Global ADMIN only. Includes blocked users and returns an empty array for users without roles.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User role assignments"),
            @ApiResponse(responseCode = "400", description = "Invalid user ID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @GetMapping
    public ResponseEntity<List<GetUserRoleResponseDto>> getRoles(
            @Parameter(description = "User UUID") @PathVariable UUID id) {
        return ResponseEntity.ok(processor.getRoles(id).stream().map(mapper::toGetUserRoleResponseDto).toList());
    }

    @Operation(summary = "Grant a role",
            description = "Global ADMIN only. Specify a competition UUID for a scoped role or null for a global role. An optional reason is stored in the audit log.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Role granted"),
            @ApiResponse(responseCode = "400", description = "Invalid assignment",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User or competition not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Role already assigned in this context",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @PostMapping
    public ResponseEntity<GetUserRoleResponseDto> grantRole(
            @Parameter(description = "User UUID") @PathVariable UUID id,
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
            @Valid @RequestBody CreateUserRoleRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toGetUserRoleResponseDto(processor.grantRole(id, request, principal.getUserId())));
    }

    @Operation(summary = "Revoke a role assignment",
            description = "Global ADMIN only. The last active global administrator must retain their ADMIN role.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Role revoked"),
            @ApiResponse(responseCode = "400", description = "Invalid user or assignment ID",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "404", description = "User or owned assignment not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class))),
            @ApiResponse(responseCode = "409", description = "Cannot revoke the last active global administrator",
                    content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    })
    @DeleteMapping("/{roleId}")
    public ResponseEntity<Void> revokeRole(
            @Parameter(description = "User UUID") @PathVariable UUID id,
            @Parameter(description = "Role assignment UUID") @PathVariable UUID roleId,
            @Parameter(hidden = true) @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "Optional reason stored in the audit log") @RequestParam(required = false)
            String reason) {
        processor.revokeRole(id, roleId, principal.getUserId(), reason);
        return ResponseEntity.noContent().build();
    }
}
