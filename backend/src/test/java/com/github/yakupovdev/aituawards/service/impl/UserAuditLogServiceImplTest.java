package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.model.entity.UserAuditLog;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.repository.UserAuditLogRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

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
    void recordsRoleAndStatusChangeWithoutAnActorForSystemEvents() {
        SecurityContextHolder.clearContext();
        UUID targetUserId = UUID.randomUUID();

        service.recordChange(targetUserId, Role.ADMIN, Role.EXPERT, true, false);

        ArgumentCaptor<UserAuditLog> audit = ArgumentCaptor.forClass(UserAuditLog.class);
        verify(auditLogRepository).save(audit.capture());
        assertNull(audit.getValue().getActorUserId());
        assertEquals(targetUserId, audit.getValue().getTargetUserId());
        assertEquals(Role.ADMIN, audit.getValue().getPreviousRole());
        assertEquals(Role.EXPERT, audit.getValue().getNewRole());
        assertTrue(audit.getValue().getPreviousEnabled());
        assertFalse(audit.getValue().getNewEnabled());
    }
}
