package com.github.yakupovdev.aituawards.model.dto.user.request;

import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

public record GetUsersRequestDto(
        String search,
        Role role,
        @Min(value = 0, message = "Page must be zero or greater") Integer page,
        @Min(value = 1, message = "Page size must be at least 1")
        @Max(value = 100, message = "Page size must be at most 100") Integer size,
        @Pattern(regexp = "name|createdAt", message = "Sort field must be name or createdAt") String sortBy,
        @Pattern(regexp = "(?i)asc|desc", message = "Sort direction must be asc or desc") String direction
) {
}
