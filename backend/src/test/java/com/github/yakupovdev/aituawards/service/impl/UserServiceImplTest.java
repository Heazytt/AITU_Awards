package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.repository.UserRepository;
import com.github.yakupovdev.aituawards.service.UserAuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserAuditLogService auditLogService;

    @Mock
    private UserMapper userMapper;

    @InjectMocks
    private UserServiceImpl service;

    @Test
    void microsoftLoginLinksPrecreatedAccountWithoutChangingItsRole() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        User user = user(Role.EXPERT);
        user.setEmail("expert@aitu.kz");
        UserDto dto = new UserDto(user.getId(), user.getDisplayName(), user.getEmail(), Role.EXPERT, false);

        when(userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("expert@aitu.kz")).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);
        when(userMapper.toUserDto(user)).thenReturn(dto);

        assertEquals(dto, service.getOrCreateMicrosoftUser(tenantId, objectId,
                "Name from Microsoft", "EXPERT@AITU.KZ"));
        assertEquals(tenantId, user.getMicrosoftTenantId());
        assertEquals(objectId, user.getMicrosoftObjectId());
        assertEquals(Role.EXPERT, user.getRole());
        assertEquals("Existing name", user.getDisplayName());
        verify(auditLogService, never()).recordChange(any(), any(), any(), any(), any());
    }

    @Test
    void duplicateEmailIsRejectedBeforeCreate() {
        when(userRepository.existsByEmailIgnoreCase("expert@aitu.kz")).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.createUser(new CreateUserRequestDto("EXPERT@AITU.KZ", "Expert", Role.EXPERT)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void listUsesSearchRoleAndNameSorting() {
        User user = user(Role.EXPERT);
        GetUserResponseDto dto = new GetUserResponseDto(user.getId(), "expert@aitu.kz",
                user.getDisplayName(), Role.EXPERT, true, null);
        when(userRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 5), 1));
        when(userMapper.toGetUserResponseDto(user)).thenReturn(dto);

        var result = service.getUsers(new GetUsersRequestDto(" AITU ", Role.EXPERT,
                0, 5, "name", "asc"));

        assertEquals(List.of(dto), result.data());
        assertEquals(0, result.pagination().page());
        assertEquals(1, result.pagination().totalElements());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findAll(any(Specification.class), pageable.capture());
        assertEquals("displayName", pageable.getValue().getSort().iterator().next().getProperty());
        assertTrue(pageable.getValue().getSort().iterator().next().isAscending());
    }

    @Test
    void lastActiveAdminCannotBeDemoted() {
        User admin = user(Role.ADMIN);
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.findActiveByRoleForUpdate(Role.ADMIN)).thenReturn(List.of(admin));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.updateUser(admin.getId(),
                        new UpdateUserRequestDto("Admin", Role.EXPERT, true)));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals(Role.ADMIN, admin.getRole());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void roleChangeIsRecordedWhenAnotherAdminRemains() {
        User admin = user(Role.ADMIN);
        User otherAdmin = user(Role.ADMIN);
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.findActiveByRoleForUpdate(Role.ADMIN)).thenReturn(List.of(admin, otherAdmin));
        when(userRepository.saveAndFlush(admin)).thenReturn(admin);

        service.updateUser(admin.getId(), new UpdateUserRequestDto("Renamed", Role.EXPERT, true));

        assertEquals(Role.EXPERT, admin.getRole());
        verify(auditLogService).recordChange(admin.getId(), Role.ADMIN, Role.EXPERT, true, true);
    }

    @Test
    void deleteDeactivatesUserAndRecordsStatusChange() {
        User user = user(Role.PARTICIPANT);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        service.deleteUser(user.getId());

        assertTrue(user.isBlocked());
        assertFalse(user.isDeleted());
        verify(userRepository).saveAndFlush(user);
        verify(auditLogService).recordChange(user.getId(), Role.PARTICIPANT,
                Role.PARTICIPANT, true, false);
    }

    private User user(Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        user.setDisplayName("Existing name");
        user.setRole(role);
        return user;
    }
}
