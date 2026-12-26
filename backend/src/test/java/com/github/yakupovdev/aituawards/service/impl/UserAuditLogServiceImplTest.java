package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.model.entity.UserAuditLog;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;
import com.github.yakupovdev.aituawards.repository.UserAuditLogRepository;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAuditLogServiceImplTest {

    @Mock
    private UserAuditLogRepository auditLogRepository;

    @InjectMocks
    private UserAuditLogServiceImpl service;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordsStatusChangeWithoutAnActorForSystemEvents() {
        SecurityContextHolder.clearContext();
        UUID targetUserId = UUID.randomUUID();

        service.recordStatusChange(targetUserId, true, false);

        ArgumentCaptor<UserAuditLog> audit = ArgumentCaptor.forClass(UserAuditLog.class);
        verify(auditLogRepository).save(audit.capture());
        assertNull(audit.getValue().getActorUserId());
        assertEquals(targetUserId, audit.getValue().getTargetUserId());
        assertNull(audit.getValue().getPreviousRole());
        assertNull(audit.getValue().getNewRole());
        assertTrue(audit.getValue().getPreviousEnabled());
        assertFalse(audit.getValue().getNewEnabled());
    }

    @Test
    void recordsCurrentUserAsActor() {
        UUID actorId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UserPrincipal principal = mock(UserPrincipal.class);
        Authentication authentication = mock(Authentication.class);
        when(principal.getUserId()).thenReturn(actorId);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getPrincipal()).thenReturn(principal);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        service.recordStatusChange(targetId, false, true);

        ArgumentCaptor<UserAuditLog> audit = ArgumentCaptor.forClass(UserAuditLog.class);
        verify(auditLogRepository).save(audit.capture());
        assertEquals(actorId, audit.getValue().getActorUserId());
        assertEquals(targetId, audit.getValue().getTargetUserId());
    }

    @Test
    void recordsRoleRevocationAndCompetitionContext() {
        UUID actorId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UUID competitionId = UUID.randomUUID();

        service.recordRoleChange(actorId, targetId, UserAuditAction.ROLE_REVOKED, Role.EXPERT, competitionId);

        var audit = ArgumentCaptor.forClass(UserAuditLog.class);
        verify(auditLogRepository).save(audit.capture());
        assertEquals(actorId, audit.getValue().getActorUserId());
        assertEquals(targetId, audit.getValue().getTargetUserId());
        assertEquals(UserAuditAction.ROLE_REVOKED, audit.getValue().getAction());
        assertEquals(Role.EXPERT, audit.getValue().getPreviousRole());
        assertNull(audit.getValue().getNewRole());
        assertEquals(competitionId, audit.getValue().getCompetitionId());
    }
}
