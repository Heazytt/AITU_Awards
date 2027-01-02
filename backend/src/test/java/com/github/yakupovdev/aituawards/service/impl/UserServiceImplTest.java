package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.UserRoleSummaryDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.repository.UserRepository;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import com.github.yakupovdev.aituawards.service.UserRoleService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    private static final CreateUserRoleRequestDto EXPERT = new CreateUserRoleRequestDto(Role.EXPERT, null);
    private static final CreateUserRoleRequestDto PARTICIPANT = new CreateUserRoleRequestDto(Role.PARTICIPANT, null);

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private UserRoleService userRoleService;

    @Mock
    private UserMapper userMapper;

    @Mock
    private UserCredentialsService credentials;

    @InjectMocks
    private UserServiceImpl service;

    @Test
    void microsoftLoginLinksPrecreatedAccountWithoutChangingItsRoles() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        User user = user();
        user.setEmail("expert@aitu.kz");
        var roles = List.of(assignment(user.getId(), Role.EXPERT), assignment(user.getId(), Role.ADMIN));
        UserDto dto = new UserDto(user.getId(), user.getDisplayName(), user.getEmail(), roles, false);

        when(userRepository.findByEmailForUpdate("expert@aitu.kz")).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);
        when(userRoleService.getRoles(user.getId())).thenReturn(roles);
        when(userMapper.toUserDto(user, roles)).thenReturn(dto);

        assertEquals(dto, service.getOrCreateMicrosoftUser(tenantId, objectId,
                "Name from Microsoft", "EXPERT@AITU.KZ"));
        assertEquals(tenantId, user.getMicrosoftTenantId());
        assertEquals(objectId, user.getMicrosoftObjectId());
        assertEquals("Existing name", user.getDisplayName());
        verify(userRoleService, never()).grantRole(any(), any(), any());
        verify(auditLogService).record(user.getId(), AuditEvent.user(AuditAction.USER_MICROSOFT_LINKED, user.getId(),
                Map.of("microsoftLinked", false), Map.of("microsoftLinked", true), null));
        verifyNoMoreInteractions(auditLogService);
    }

    @Test
    void duplicateEmailIsRejectedBeforeCreate() {
        when(userRepository.existsByEmailIgnoreCase("expert@aitu.kz")).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class, () -> service.createUser(
                new CreateUserRequestDto("EXPERT@AITU.KZ", "Expert", List.of(EXPERT)), UUID.randomUUID()));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void createUserNormalizesInputGrantsExplicitRolesAndRecordsCreation() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        var requestedRoles = List.of(EXPERT, PARTICIPANT);
        var roles = List.of(assignment(id, Role.EXPERT), assignment(id, Role.PARTICIPANT));
        var response = new GetUserResponseDto(id, "expert@aitu.kz", "Expert",
                List.of(new UserRoleSummaryDto(Role.EXPERT, null), new UserRoleSummaryDto(Role.PARTICIPANT, null)),
                true, null);
        stubInsert(id);
        when(userRoleService.grantRole(id, EXPERT, actor)).thenReturn(roles.get(0));
        when(userRoleService.grantRole(id, PARTICIPANT, actor)).thenReturn(roles.get(1));
        when(userMapper.toGetUserResponseDto(any(User.class), eq(roles))).thenReturn(response);

        assertEquals(response, service.createUser(
                new CreateUserRequestDto(" EXPERT@AITU.KZ ", " Expert ", requestedRoles), actor));

        var user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertEquals("expert@aitu.kz", user.getValue().getEmail());
        assertEquals("Expert", user.getValue().getDisplayName());
        verify(userRoleService).validateInitialRoles(requestedRoles);
        var event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditLogService).record(eq(actor), event.capture());
        assertEquals(AuditAction.USER_CREATED, event.getValue().action());
        assertEquals(id, event.getValue().entityId());
        assertNull(event.getValue().oldValue());
        var snapshot = new tools.jackson.databind.json.JsonMapper().valueToTree(event.getValue().newValue());
        assertEquals("Expert", snapshot.path("name").asText());
        assertEquals("expert@aitu.kz", snapshot.path("email").asText());
        assertTrue(snapshot.path("enabled").asBoolean());
    }

    @Test
    void unknownIntegrityViolationIsPreserved() {
        var original = new DataIntegrityViolationException("unrelated check");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(original);

        assertSame(original, assertThrows(DataIntegrityViolationException.class, () -> service.createUser(
                new CreateUserRequestDto("expert@aitu.kz", "Expert", List.of(EXPERT)), UUID.randomUUID())));
        verify(userRoleService, never()).grantRole(any(), any(), any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void getMeReturnsMappedCurrentUserWithRoles() {
        User user = user();
        user.setEmail("user@aitu.kz");
        var roles = List.of(assignment(user.getId(), Role.PARTICIPANT));
        var response = new GetMeResponseDto(user.getId(), "user@aitu.kz", "Existing name",
                List.of(new UserRoleSummaryDto(Role.PARTICIPANT, null)), null);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRoleService.getRoles(user.getId())).thenReturn(roles);
        when(userMapper.toGetMeResponseDto(user, roles)).thenReturn(response);

        assertEquals(response, service.getMe(user.getId()));
        verify(userMapper).toGetMeResponseDto(user, roles);
    }

    @Test
    void getUserByIdThrowsNotFoundForMissingUser() {
        assertThrows(NotFoundException.class, () -> service.getUserById(UUID.randomUUID()));
        verifyNoInteractions(userMapper, userRoleService);
    }

    @Test
    void listMapsPageAndAppliesNameSortWithBatchedRoles() {
        User user = user();
        var roles = List.of(assignment(user.getId(), Role.EXPERT));
        var dto = new GetUserResponseDto(user.getId(), "expert@aitu.kz", user.getDisplayName(),
                List.of(new UserRoleSummaryDto(Role.EXPERT, null)), true, null);
        when(userRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 5), 1));
        when(userRoleService.getRolesByUserIds(List.of(user.getId()))).thenReturn(Map.of(user.getId(), roles));
        when(userMapper.toGetUserResponseDto(user, roles)).thenReturn(dto);

        var result = service.getUsers(new GetUsersRequestDto(" AITU ", Role.EXPERT, 0, 5, "name", "asc"));

        assertEquals(List.of(dto), result.data());
        assertEquals(0, result.pagination().page());
        assertEquals(1, result.pagination().totalElements());
        var pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(userRepository).findAll(any(Specification.class), pageable.capture());
        assertEquals("displayName", pageable.getValue().getSort().iterator().next().getProperty());
        assertTrue(pageable.getValue().getSort().iterator().next().isAscending());
        verify(userRoleService, never()).getRoles(any());
    }

    @Test
    void lastActiveAdminCannotLoseGlobalAdminRole() {
        UUID id = UUID.randomUUID();
        when(userRepository.existsActiveUserWithGlobalRole(id, Role.ADMIN)).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class, () -> service.preventLastAdminRemoval(id));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void blocksAdminWhenAnotherAdminRemainsAndKeepsAssignments() {
        User admin = user();
        var roles = List.of(assignment(admin.getId(), Role.ADMIN));
        when(userRepository.findByIdForUpdate(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.existsActiveUserWithGlobalRole(admin.getId(), Role.ADMIN)).thenReturn(true);
        when(userRepository.existsOtherActiveUserWithGlobalRole(admin.getId(), Role.ADMIN)).thenReturn(true);
        when(userRepository.saveAndFlush(admin)).thenReturn(admin);
        when(userRoleService.getRoles(admin.getId())).thenReturn(roles);

        service.updateUser(admin.getId(), new UpdateUserRequestDto("Renamed", false));

        assertTrue(admin.isBlocked());
        verify(userMapper).toGetUserResponseDto(admin, roles);
        verify(userRoleService, never()).revokeRole(any(), any(), any());
        verify(auditLogService).record(AuditEvent.user(AuditAction.USER_BLOCKED, admin.getId(),
                Map.of("enabled", true), Map.of("enabled", false), null));
        verify(auditLogService).record(AuditEvent.user(AuditAction.USER_UPDATED, admin.getId(),
                Map.of("name", "Existing name"), Map.of("name", "Renamed"), null));
    }

    @Test
    void updateNameRecordsOnlyTheNameChange() {
        User user = user();
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        service.updateUser(user.getId(), new UpdateUserRequestDto(" New Name ", true));

        assertEquals("New Name", user.getDisplayName());
        verify(auditLogService).record(AuditEvent.user(AuditAction.USER_UPDATED, user.getId(),
                Map.of("name", "Existing name"), Map.of("name", "New Name"), null));
        verifyNoMoreInteractions(auditLogService);
    }

    @Test
    void deleteDeactivatesUserAndRecordsStatusChange() {
        User user = user();
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        service.deleteUser(user.getId(), null);

        assertTrue(user.isBlocked());
        assertFalse(user.isDeleted());
        verify(userRepository).saveAndFlush(user);
        verify(auditLogService).record(AuditEvent.user(AuditAction.USER_BLOCKED, user.getId(),
                Map.of("enabled", true), Map.of("enabled", false), null));
    }

    @Test
    void deleteAlreadyBlockedUserIsIdempotent() {
        User user = user();
        user.setBlocked(true);
        var response = new DeleteUserResponseDto(user.getId(), false);
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(userMapper.toDeleteUserResponseDto(user)).thenReturn(response);

        assertEquals(response, service.deleteUser(user.getId(), null));
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void firstMicrosoftLoginCreatesParticipantAndRecordsCreation() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        stubInsert(userId);
        when(userRoleService.grantRole(userId, PARTICIPANT, null))
                .thenReturn(assignment(userId, Role.PARTICIPANT));

        service.getOrCreateMicrosoftUser(tenantId, objectId, "New User", "NEW@AITU.KZ");

        var user = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(user.capture());
        assertEquals("new@aitu.kz", user.getValue().getEmail());
        assertEquals(tenantId, user.getValue().getMicrosoftTenantId());
        assertEquals(objectId, user.getValue().getMicrosoftObjectId());
        verify(userRoleService).grantRole(userId, PARTICIPANT, null);
        var event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditLogService).record(isNull(), event.capture());
        assertEquals(AuditAction.USER_CREATED, event.getValue().action());
        assertEquals(userId, event.getValue().entityId());
        verify(auditLogService).record(userId, AuditEvent.user(AuditAction.USER_MICROSOFT_LINKED, userId,
                Map.of("microsoftLinked", false), Map.of("microsoftLinked", true), null));
    }

    @Test
    void linkedUserWithoutRolesCannotSignInAndParticipantIsNotRestored() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        User user = user();
        user.setMicrosoftTenantId(tenantId);
        user.setMicrosoftObjectId(objectId);
        when(userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId))
                .thenReturn(Optional.of(user));

        var error = assertThrows(ForbiddenException.class,
                () -> service.getOrCreateMicrosoftUser(tenantId, objectId, "Name", null));

        assertEquals("User has no assigned roles", error.getMessage());
        verify(userRepository, never()).saveAndFlush(any());
        verify(userRoleService, never()).grantRole(any(), any(), any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void blockedMicrosoftUserCannotSignIn() {
        UUID tenantId = UUID.randomUUID();
        UUID objectId = UUID.randomUUID();
        User user = user();
        user.setBlocked(true);
        when(userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId))
                .thenReturn(Optional.of(user));

        assertThrows(ForbiddenException.class,
                () -> service.getOrCreateMicrosoftUser(tenantId, objectId, "Name", "user@aitu.kz"));
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(userRoleService, auditLogService);
    }

    @Test
    void lastActiveAdminCannotBeBlockedThroughDelete() {
        User admin = user();
        when(userRepository.findByIdForUpdate(admin.getId())).thenReturn(Optional.of(admin));
        when(userRepository.existsActiveUserWithGlobalRole(admin.getId(), Role.ADMIN)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.deleteUser(admin.getId(), null));
        assertFalse(admin.isBlocked());
        var order = inOrder(userRoleService, userRepository);
        order.verify(userRoleService).lockAdminChanges();
        order.verify(userRepository).existsActiveUserWithGlobalRole(admin.getId(), Role.ADMIN);
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void invalidSortIsRejectedBeforeQuery() {
        assertThrows(BadRequestException.class,
                () -> service.getUsers(new GetUsersRequestDto(null, null, 0, 20, "role", "asc")));
        verify(userRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    private void stubInsert(UUID id) {
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User candidate = invocation.getArgument(0);
            ReflectionTestUtils.setField(candidate, "id", id);
            return candidate;
        });
    }

    private User user() {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        user.setDisplayName("Existing name");
        return user;
    }

    private UserRoleDto assignment(UUID id, Role role) {
        return new UserRoleDto(UUID.randomUUID(), id, role, null);
    }
}
