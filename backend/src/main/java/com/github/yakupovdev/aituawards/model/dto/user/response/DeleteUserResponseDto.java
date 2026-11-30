package com.github.yakupovdev.aituawards.model.dto.user.response;

import java.util.UUID;

public record DeleteUserResponseDto(
        UUID id,
        boolean enabled
) {
}
