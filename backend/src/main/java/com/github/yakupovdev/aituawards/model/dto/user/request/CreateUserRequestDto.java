package com.github.yakupovdev.aituawards.model.dto.user.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CreateUserRequestDto(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 320, message = "Email must be at most 320 characters")
        String email,

        @NotBlank(message = "Name is required")
        @Size(max = 255, message = "Name must be at most 255 characters")
        String name,

        @NotEmpty(message = "At least one role is required")
        List<@NotNull(message = "Role assignment is required") @Valid CreateUserRoleRequestDto> roles,

        Boolean createPassword,

        UUID microsoftTenantId,

        UUID microsoftObjectId
) {
    public CreateUserRequestDto(String email, String name, List<CreateUserRoleRequestDto> roles) {
        this(email, name, roles, false, null, null);
    }
}
