package com.github.yakupovdev.aituawards.model.dto.user.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CreateUserResponseDto(
        UUID id,
        String email,
        String name,
        List<UserRoleSummaryDto> roles,
        boolean enabled,
        Instant createdAt,
        @JsonInclude(JsonInclude.Include.NON_NULL) String temporaryPassword
) {
    @Override
    public String toString() {
        return "CreateUserResponseDto[id=" + id + "]";
    }
}
