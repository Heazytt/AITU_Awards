package com.github.yakupovdev.aituawards.model.dto.auth.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MicrosoftLinkRequestDto(
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
        @NotNull(message = "Current password is required")
        @Size(min = 1, max = 128, message = "Current password must be between 1 and 128 characters")
        String currentPassword
) {
    @Override
    public String toString() {
        return "MicrosoftLinkRequestDto";
    }
}
