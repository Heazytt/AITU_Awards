package com.github.yakupovdev.aituawards.model.dto.user;

import java.util.List;
import java.util.UUID;

public record UserDto(
        UUID id,
        String displayName,
        String email,
        List<UserRoleDto> roles,
        boolean blocked
) {
}
