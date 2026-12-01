package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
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
import static org.mockito.Mockito.verifyNoInteractions;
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
    void createUserNormalizesInputAndRecordsCreation() {
        User saved = user(Role.EXPERT);
        GetUserResponseDto response = new GetUserResponseDto(saved.getId(), "expert@aitu.kz",
                "Expert", Role.EXPERT, true, null);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User candidate = invocation.getArgument(0);
            ReflectionTestUtils.setField(candidate, "id", saved.getId());
            return candidate;
        });
        when(userMapper.toGetUserResponseDto(any(User.class))).thenReturn(response);

        GetUserResponseDto result = service.createUser(
                new CreateUserRequestDto(" EXPERT@AITU.KZ ", " Expert ", Role.EXPERT));

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertEquals("expert@aitu.kz", user.getValue().getEmail());
        assertEquals("Expert", user.getValue().getDisplayName());
        assertEquals(Role.EXPERT, user.getValue().getRole());
        assertEquals(response, result);
        verify(auditLogService).recordChange(saved.getId(), null, Role.EXPERT, null, true);
    }

    @Test
    void getMeReturnsMappedCurrentUser() {
        User user = user(Role.PARTICIPANT);
        user.setEmail("user@aitu.kz");
        GetMeResponseDto response = new GetMeResponseDto(user.getId(), "user@aitu.kz",
                "Existing name", Role.PARTICIPANT, null);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userMapper.toGetMeResponseDto(user)).thenReturn(response);

        assertEquals(response, service.getMe(user.getId()));
        verify(userMapper).toGetMeResponseDto(user);
    }

    @Test
    void getUserByIdThrowsNotFoundForMissingUser() {
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.getUserById(missingId));
        verifyNoInteractions(userMapper);
    }

    @Test
    void listMapsPageAndAppliesNameSort() {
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
    void updateNameWithoutRoleOrStatusChangeDoesNotWriteAuditLog() {
        User user = user(Role.EXPERT);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        service.updateUser(user.getId(), new UpdateUserRequestDto(" New Name ", Role.EXPERT, true));

        assertEquals("New Name", user.getDisplayName());
        verifyNoInteractions(auditLogService);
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

    @Test
    void deleteAlreadyBlockedUserIsIdempotent() {
        User user = user(Role.PARTICIPANT);
        user.setBlocked(true);
        DeleteUserResponseDto response = new DeleteUserResponseDto(user.getId(), false);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userMapper.toDeleteUserResponseDto(user)).thenReturn(response);

        assertEquals(response, service.deleteUser(user.getId()));
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void firstMicrosoftLoginCreatesParticipantAndRecordsCreation() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        when(userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId))
                .thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("new@aitu.kz")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
            return user;
        });

        service.getOrCreateMicrosoftUser(tenantId, objectId, "New User", "NEW@AITU.KZ");

        ArgumentCaptor<User> user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertEquals("new@aitu.kz", user.getValue().getEmail());
        assertEquals(Role.PARTICIPANT, user.getValue().getRole());
        assertEquals(tenantId, user.getValue().getMicrosoftTenantId());
        assertEquals(objectId, user.getValue().getMicrosoftObjectId());
        verify(auditLogService).recordChange(user.getValue().getId(), null,
                Role.PARTICIPANT, null, true);
    }

    @Test
    void blockedMicrosoftUserCannotSignIn() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        User user = user(Role.PARTICIPANT);
        user.setBlocked(true);
        when(userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId))
                .thenReturn(Optional.of(user));

        assertThrows(ForbiddenException.class,
                () -> service.getOrCreateMicrosoftUser(tenantId, objectId, "Name", "user@aitu.kz"));
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void lastActiveAdminCannotBeDeleted() {
        User admin = user(Role.ADMIN);
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.findActiveByRoleForUpdate(Role.ADMIN)).thenReturn(List.of(admin));

        assertThrows(ConflictException.class, () -> service.deleteUser(admin.getId()));
        assertFalse(admin.isBlocked());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void invalidSortIsRejectedBeforeQuery() {
        assertThrows(BadRequestException.class,
                () -> service.getUsers(new GetUsersRequestDto(null, null, 0, 20, "role", "asc")));
        verify(userRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    private User user(Role role) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        user.setDisplayName("Existing name");
        user.setRole(role);
        return user;
    }
}
