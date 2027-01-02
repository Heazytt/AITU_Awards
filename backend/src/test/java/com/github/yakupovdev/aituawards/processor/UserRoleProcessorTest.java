package com.github.yakupovdev.aituawards.processor;

import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.service.UserRoleService;
import com.github.yakupovdev.aituawards.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserRoleProcessorTest {

    @Mock
    private UserService userService;

    @Mock
    private UserRoleService roleService;

    @InjectMocks
    private UserRoleProcessor processor;

    @Test
    void missingUserCannotBeGrantedRole() {
        UUID userId = UUID.randomUUID();
        doThrow(new NotFoundException("User not found")).when(userService).requireExistingUser(userId);

        assertThrows(NotFoundException.class, () -> processor.grantRole(userId,
                new CreateUserRoleRequestDto(Role.EXPERT, null), UUID.randomUUID()));
        verify(roleService, never()).grantRole(any(), any(), any());
    }

    @Test
    void locksBeforeCheckingLastAdminAndDoesNotRevokeOnConflict() {
        UUID userId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        when(roleService.getRole(userId, roleId)).thenReturn(new UserRoleDto(roleId, userId, Role.ADMIN, null));
        doThrow(new ConflictException("Last active administrator"))
                .when(userService).preventLastAdminRemoval(userId);

        assertThrows(ConflictException.class, () -> processor.revokeRole(userId, roleId, UUID.randomUUID(), null));

        var order = inOrder(roleService, userService);
        order.verify(roleService).lockAdminChanges();
        order.verify(userService).requireExistingUser(userId);
        order.verify(roleService).getRole(userId, roleId);
        order.verify(userService).preventLastAdminRemoval(userId);
        verify(roleService, never()).revokeRole(any(), any(), any());
    }
}
