package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.repository.UserCredentialsRepository;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserCredentialsServiceImplTest {

    @Mock
    private UserCredentialsRepository repository;

    @Mock
    private EntityManager entityManager;

    @Mock
    private AuditLogService audit;

    @Mock
    private PasswordEncoder encoder;

    @Test
    void credentialCreationAuditsOnlySafePasswordMetadata() {
        UUID userId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        var service = new UserCredentialsServiceImpl(repository, entityManager, audit, encoder, Duration.ofHours(1));
        String hash = "encoded-password";
        when(entityManager.getReference(User.class, userId)).thenReturn(new User());
        when(encoder.encode(anyString())).thenReturn(hash);

        var response = service.create(userId, actorId);

        var recorded = ArgumentCaptor.forClass(AuditEvent.class);
        verify(audit).record(eq(actorId), recorded.capture());
        AuditEvent event = recorded.getValue();
        assertEquals(AuditAction.USER_CREDENTIALS_CREATED, event.action());
        assertEquals(userId, event.entityId());
        assertNull(event.oldValue());

        var snapshot = new JsonMapper().valueToTree(event.newValue());
        assertEquals(3, snapshot.size());
        assertEquals(1L, snapshot.path("credentialVersion").asLong());
        assertTrue(snapshot.path("mustChangePassword").asBoolean());
        assertTrue(snapshot.hasNonNull("passwordChangedAt"));
        assertFalse(snapshot.toString().contains(hash));
        assertFalse(snapshot.toString().contains(response.temporaryPassword()));
    }
}
