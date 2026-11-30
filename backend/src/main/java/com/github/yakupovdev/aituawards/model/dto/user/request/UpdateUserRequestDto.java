package com.github.yakupovdev.aituawards.model.dto.user.request;

import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserRequestDto(
        @NotBlank(message = "Name is required")
        @Size(max = 255, message = "Name must be at most 255 characters")
        String name,

        @NotNull(message = "Role is required")
        Role role,

        @NotNull(message = "Enabled status is required")
        Boolean enabled
) {
}
