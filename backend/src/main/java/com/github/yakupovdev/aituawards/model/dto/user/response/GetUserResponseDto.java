package com.github.yakupovdev.aituawards.model.dto.user.response;

import com.github.yakupovdev.aituawards.model.enums.Role;

import java.time.Instant;
import java.util.UUID;

public record GetUserResponseDto(
        UUID id,
        String email,
        String name,
        Role role,
        boolean enabled,
        Instant createdAt
) {
}
