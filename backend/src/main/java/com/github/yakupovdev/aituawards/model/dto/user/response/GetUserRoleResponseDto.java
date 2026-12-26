package com.github.yakupovdev.aituawards.model.dto.user.response;

import com.github.yakupovdev.aituawards.model.enums.Role;

import java.util.UUID;

public record GetUserRoleResponseDto(UUID id, Role role, UUID competitionId) {
}
