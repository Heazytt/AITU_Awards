package com.github.yakupovdev.aituawards.model.dto.auth.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoginRequestDto(
        @NotBlank(message = "Email is required")
        @Size(max = 320, message = "Email must be at most 320 characters")
        String email,
        @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
        @NotNull(message = "Password is required")
        @Size(min = 1, max = 128, message = "Password must be between 1 and 128 characters")
        String password
) {
    @Override
    public String toString() {
        return "LoginRequestDto";
    }
}
