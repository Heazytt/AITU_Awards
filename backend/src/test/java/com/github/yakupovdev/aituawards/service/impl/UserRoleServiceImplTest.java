package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserRoleMapper;
import com.github.yakupovdev.aituawards.mapper.UserRoleMapperImpl;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.entity.UserRole;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;
import com.github.yakupovdev.aituawards.repository.UserRoleRepository;
import com.github.yakupovdev.aituawards.service.UserAuditLogService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserRoleServiceImplTest {

    private static final CreateUserRoleRequestDto EXPERT = new CreateUserRoleRequestDto(Role.EXPERT, null);

    @Mock
    private UserRoleRepository repository;

    @Spy
    private UserRoleMapper mapper = new UserRoleMapperImpl();

    @Mock
    private UserAuditLogService audit;

    @InjectMocks
    private UserRoleServiceImpl service;

    @Test
    void rejectsEmptyInitialRoles() {
        assertThrows(BadRequestException.class, () -> service.validateInitialRoles(List.of()));
        verifyNoInteractions(repository, audit);
    }

    @Test
    void rejectsDuplicateInitialAssignments() {
        var error = assertThrows(BadRequestException.class, () -> service.validateInitialRoles(
                List.of(EXPERT, new CreateUserRoleRequestDto(Role.EXPERT, null))));
        assertEquals("Duplicate role assignment", error.getMessage());
        verifyNoInteractions(repository, audit);
    }

    @Test
    void rejectsCompetitionIdBeforeWriting() {
        var request = new CreateUserRoleRequestDto(Role.EXPERT, UUID.randomUUID());

        assertThrows(BadRequestException.class, () -> service.grantRole(UUID.randomUUID(), request, UUID.randomUUID()));
        verifyNoInteractions(repository, audit);
    }

    @Test
    void grantsAdditionalRoleWithActorAndAudit() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        var response = new UserRoleDto(UUID.randomUUID(), id, Role.EXPERT, null);
        when(repository.saveAndFlush(any(UserRole.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doReturn(response).when(mapper).toUserRoleDto(any(UserRole.class));

        assertEquals(response, service.grantRole(id, EXPERT, actor));

        var assignment = ArgumentCaptor.forClass(UserRole.class);
        verify(repository).saveAndFlush(assignment.capture());
        assertEquals(id, assignment.getValue().getUserId());
        assertEquals(Role.EXPERT, assignment.getValue().getRole());
        assertEquals(actor, assignment.getValue().getCreatedBy());
        verify(audit).recordRoleChange(actor, id, UserAuditAction.ROLE_GRANTED, Role.EXPERT, null);
    }

    @Test
    void translatesKnownUniquenessViolationAfterConcurrentInsertWithoutAuditing() {
        var cause = new DataIntegrityViolationException("duplicate",
                new ConstraintViolationException("unique", new SQLException(), "uk_user_roles_global"));
        when(repository.saveAndFlush(any(UserRole.class))).thenThrow(cause);

        var error = assertThrows(ConflictException.class,
                () -> service.grantRole(UUID.randomUUID(), EXPERT, UUID.randomUUID()));

        assertSame(cause, error.getCause());
        verifyNoInteractions(audit);
    }

    @Test
    void revokesSpecificAssignmentAndAuditsItsScope() {
        UUID userId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID competitionId = UUID.randomUUID();
        var assignment = new UserRole(userId, Role.EXPERT, competitionId, null);
        when(repository.findByIdAndUserId(roleId, userId)).thenReturn(Optional.of(assignment));

        service.revokeRole(new UserRoleDto(roleId, userId, Role.EXPERT, competitionId), actor);

        verify(repository).delete(assignment);
        verify(audit).recordRoleChange(actor, userId, UserAuditAction.ROLE_REVOKED, Role.EXPERT, competitionId);
    }

    @Test
    void cannotRevokeAnAssignmentOwnedBySomeoneElse() {
        assertThrows(NotFoundException.class, () -> service.revokeRole(
                new UserRoleDto(UUID.randomUUID(), UUID.randomUUID(), Role.EXPERT, null), UUID.randomUUID()));

        verify(repository, never()).delete(any());
        verifyNoInteractions(audit);
    }
}
