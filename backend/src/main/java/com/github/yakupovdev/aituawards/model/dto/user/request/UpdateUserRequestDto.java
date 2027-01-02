package com.github.yakupovdev.aituawards.model.dto.user.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserRequestDto(
        @NotBlank(message = "Name is required")
        @Size(max = 255, message = "Name must be at most 255 characters")
        String name,

        @NotNull(message = "Enabled status is required")
        Boolean enabled,

        @Schema(description = "Optional reason stored in the audit log")
        String reason
) {
    public UpdateUserRequestDto(String name, Boolean enabled) {
        this(name, enabled, null);
    }
}
