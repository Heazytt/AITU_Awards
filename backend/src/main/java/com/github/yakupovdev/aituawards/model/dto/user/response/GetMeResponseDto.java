package com.github.yakupovdev.aituawards.model.dto.user.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GetMeResponseDto(
        UUID id,
        String email,
        String name,
        List<UserRoleSummaryDto> roles,
        Instant createdAt
) {
}
