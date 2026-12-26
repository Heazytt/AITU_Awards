package com.github.yakupovdev.aituawards.model.dto.user.response;

import com.github.yakupovdev.aituawards.model.enums.Role;

import java.util.UUID;

public record UserRoleSummaryDto(Role role, UUID competitionId) {
}
