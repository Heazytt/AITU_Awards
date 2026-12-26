package com.github.yakupovdev.aituawards.model.dto.user.request;

import com.github.yakupovdev.aituawards.model.enums.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateUserRoleRequestDto(
        @NotNull(message = "Role is required")
        Role role,

        @Schema(description = "Competition UUID. Must be null until competition support is available (AA-13).",
                nullable = true)
        UUID competitionId
) {
}
