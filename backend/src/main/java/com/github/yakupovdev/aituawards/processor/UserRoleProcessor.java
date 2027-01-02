package com.github.yakupovdev.aituawards.processor;

import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.service.UserRoleService;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class UserRoleProcessor {

    private final UserService userService;
    private final UserRoleService roleService;

    @Transactional(readOnly = true)
    public List<UserRoleDto> getRoles(UUID userId) {
        userService.requireExistingUser(userId);
        return roleService.getRoles(userId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserRoleDto grantRole(UUID userId, CreateUserRoleRequestDto request, UUID actorUserId) {
        roleService.lockAdminChanges();
        userService.requireExistingUser(userId);
        return roleService.grantRole(userId, request, actorUserId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void revokeRole(UUID userId, UUID roleId, UUID actorUserId, String reason) {
        roleService.lockAdminChanges();
        userService.requireExistingUser(userId);
        UserRoleDto assignment = roleService.getRole(userId, roleId);
        if (assignment.role() == Role.ADMIN && assignment.competitionId() == null) {
            userService.preventLastAdminRemoval(userId);
        }
        roleService.revokeRole(assignment, actorUserId, reason);
    }
}
