package com.github.yakupovdev.aituawards.model.dto.user.request;

import com.github.yakupovdev.aituawards.model.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateUserRoleRequestDto(
        @NotNull(message = "Role is required")
        Role role,

        @Schema(description = "UUID of an existing competition. Null assigns the role globally.",
                nullable = true)
        UUID competitionId,

        @Schema(description = "Optional reason stored in the audit log")
        String reason
) {
    public CreateUserRoleRequestDto(Role role, UUID competitionId) {
        this(role, competitionId, null);
    }
}
