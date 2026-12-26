package com.github.yakupovdev.aituawards.model.dto.user;

import com.github.yakupovdev.aituawards.model.enums.Role;

import java.util.UUID;

public record UserRoleDto(UUID id, UUID userId, Role role, UUID competitionId) {
}
