package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.UserRoleSummaryDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UserMapperTest {

    private final UserRoleMapper roles = new UserRoleMapperImpl();
    private final UserMapper users = new UserMapperImpl(roles);

    @Test
    void mapsScopeAndNameInProfilesAndAssignmentIdInManagementResponse() {
        var user = new User();
        user.setDisplayName("Expert Name");
        var assignment = new UserRoleDto(UUID.randomUUID(), UUID.randomUUID(), Role.EXPERT, UUID.randomUUID());
        var summary = new UserRoleSummaryDto(Role.EXPERT, assignment.competitionId());

        var profile = users.toGetMeResponseDto(user, List.of(assignment));
        var adminProfile = users.toGetUserResponseDto(user, List.of(assignment));

        assertEquals("Expert Name", profile.name());
        assertEquals(List.of(summary), profile.roles());
        assertEquals(profile.roles(), adminProfile.roles());
        assertTrue(adminProfile.enabled());
        assertEquals(assignment.id(), roles.toGetUserRoleResponseDto(assignment).id());
    }

    @Test
    void mapsBlockedAndDeletedUsersToDisabledAndKeepsRoleArray() {
        var user = new User();
        user.setBlocked(true);
        assertFalse(users.toGetUserResponseDto(user, List.of()).enabled());
        user.setBlocked(false);
        user.softDelete();

        var response = users.toGetUserResponseDto(user, List.of());

        assertFalse(response.enabled());
        assertFalse(users.toDeleteUserResponseDto(user).enabled());
        assertEquals(List.of(), response.roles());
    }
}
