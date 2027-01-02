package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserRoleMapper;
import com.github.yakupovdev.aituawards.mapper.UserRoleMapperImpl;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.entity.UserRole;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.repository.UserRoleRepository;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.CompetitionService;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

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
    private AuditLogService audit;

    @Mock
    private CompetitionService competitions;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private UserRoleServiceImpl service;

    @Test
    void rejectsEmptyInitialRoles() {
        assertThrows(BadRequestException.class, () -> service.validateInitialRoles(List.of()));
        verifyNoInteractions(repository, audit);
    }

    @Test
    void rejectsDuplicateInitialAssignmentsEvenWithDifferentReasons() {
        var error = assertThrows(BadRequestException.class, () -> service.validateInitialRoles(
                List.of(EXPERT, new CreateUserRoleRequestDto(Role.EXPERT, null, "Different reason"))));
        assertEquals("Duplicate role assignment", error.getMessage());
        verifyNoInteractions(repository, audit);
    }

    @Test
    void rejectsMissingCompetitionBeforeWriting() {
        var request = new CreateUserRoleRequestDto(Role.EXPERT, UUID.randomUUID());
        doThrow(new NotFoundException("Competition not found"))
                .when(competitions).requireExistingCompetition(request.competitionId());

        assertThrows(NotFoundException.class, () -> service.grantRole(UUID.randomUUID(), request, UUID.randomUUID()));
        verifyNoInteractions(repository, audit, entityManager);
    }

    @Test
    void grantsScopedRoleAndMapsIdentifiersWithActorAndAudit() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID competitionId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        var user = new User();
        var creator = new User();
        var competition = new Competition();
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(creator, "id", actor);
        ReflectionTestUtils.setField(competition, "id", competitionId);
        when(entityManager.getReference(User.class, id)).thenReturn(user);
        when(entityManager.getReference(User.class, actor)).thenReturn(creator);
        when(entityManager.getReference(Competition.class, competitionId)).thenReturn(competition);
        when(repository.saveAndFlush(any(UserRole.class))).thenAnswer(invocation -> {
            UserRole assignment = invocation.getArgument(0);
            ReflectionTestUtils.setField(assignment, "id", roleId);
            return assignment;
        });

        var request = new CreateUserRoleRequestDto(Role.EXPERT, competitionId);
        assertEquals(new UserRoleDto(roleId, id, Role.EXPERT, competitionId), service.grantRole(id, request, actor));

        var assignment = ArgumentCaptor.forClass(UserRole.class);
        verify(repository).saveAndFlush(assignment.capture());
        verify(competitions).requireExistingCompetition(competitionId);
        assertSame(user, assignment.getValue().getUser());
        assertEquals(Role.EXPERT, assignment.getValue().getRole());
        assertSame(competition, assignment.getValue().getCompetition());
        assertSame(creator, assignment.getValue().getCreatedBy());
        var event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(audit).record(eq(actor), event.capture());
        assertEquals(AuditAction.USER_ROLE_GRANTED, event.getValue().action());
        assertEquals(AuditEntityType.USER, event.getValue().entityType());
        assertEquals(id, event.getValue().entityId());
        assertEquals(competitionId, event.getValue().competitionId());
        var snapshot = new tools.jackson.databind.json.JsonMapper().valueToTree(event.getValue().newValue());
        assertEquals("EXPERT", snapshot.path("role").asText());
        assertEquals(competitionId.toString(), snapshot.path("competitionId").asText());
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
        var user = new User();
        var competition = new Competition();
        ReflectionTestUtils.setField(user, "id", userId);
        ReflectionTestUtils.setField(competition, "id", competitionId);
        var assignment = new UserRole(user, Role.EXPERT, competition, null);
        when(repository.findByIdAndUser_Id(roleId, userId)).thenReturn(Optional.of(assignment));

        service.revokeRole(new UserRoleDto(roleId, userId, Role.EXPERT, competitionId), actor, null);

        verify(repository).delete(assignment);
        var event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(audit).record(eq(actor), event.capture());
        assertEquals(AuditAction.USER_ROLE_REVOKED, event.getValue().action());
        assertEquals(AuditEntityType.USER, event.getValue().entityType());
        assertEquals(userId, event.getValue().entityId());
        assertEquals(competitionId, event.getValue().competitionId());
        var snapshot = new tools.jackson.databind.json.JsonMapper().valueToTree(event.getValue().oldValue());
        assertEquals("EXPERT", snapshot.path("role").asText());
        assertEquals(competitionId.toString(), snapshot.path("competitionId").asText());
    }

    @Test
    void cannotRevokeAnAssignmentOwnedBySomeoneElse() {
        assertThrows(NotFoundException.class, () -> service.revokeRole(
                new UserRoleDto(UUID.randomUUID(), UUID.randomUUID(), Role.EXPERT, null), UUID.randomUUID(), null));

        verify(repository, never()).delete(any());
        verifyNoInteractions(audit);
    }
}
