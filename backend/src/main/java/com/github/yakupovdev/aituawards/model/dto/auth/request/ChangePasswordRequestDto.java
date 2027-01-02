package com.github.yakupovdev.aituawards.model.dto.auth.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequestDto(
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
        @NotNull(message = "Current password is required")
        @Size(min = 1, max = 128, message = "Current password must be between 1 and 128 characters")
        String currentPassword,
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
        @NotNull(message = "New password is required")
        @Size(min = 15, max = 128, message = "New password must be between 15 and 128 characters")
        String newPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordRequestDto";
    }
}
