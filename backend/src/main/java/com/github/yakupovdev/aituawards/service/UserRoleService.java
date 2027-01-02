package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface UserRoleService {

    List<UserRoleDto> getRoles(UUID userId);

    Map<UUID, List<UserRoleDto>> getRolesByUserIds(Collection<UUID> userIds);

    UserRoleDto getRole(UUID userId, UUID roleId);

    void validateInitialRoles(List<CreateUserRoleRequestDto> roles);

    UserRoleDto grantRole(UUID userId, CreateUserRoleRequestDto request, UUID actorUserId);

    void revokeRole(UserRoleDto assignment, UUID actorUserId, String reason);

    void lockAdminChanges();
}
