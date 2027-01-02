package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.mapper.AuditLogMapperImpl;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.entity.AuditLog;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import com.github.yakupovdev.aituawards.repository.AuditLogRepository;
import com.github.yakupovdev.aituawards.security.CorrelationIdFilter;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceImplTest {

    @Mock
    private AuditLogRepository repository;

    @Mock
    private EntityManager entityManager;

    private final AuditLogMapperImpl mapper = new AuditLogMapperImpl();
    private AuditLogServiceImpl service;

    @BeforeEach
    void createService() {
        service = new AuditLogServiceImpl(repository, entityManager, new JsonMapper(), mapper);
    }

    @AfterEach
    void clearContexts() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void snapshotsActorAndUsesServerRequestCorrelationAndIp() throws Exception {
        UUID actorId = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        var actor = new User();
        actor.setDisplayName("Original Admin");
        AppPrincipal principal = setAuthenticatedActor();
        when(principal.getUserId()).thenReturn(actorId);
        when(entityManager.getReference(User.class, actorId)).thenReturn(actor);

        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.11");
        request.addHeader("X-Forwarded-For", "198.51.100.1");
        request.addHeader("X-Correlation-ID", UUID.randomUUID().toString());
        new CorrelationIdFilter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        service.record(AuditEvent.user(AuditAction.USER_UPDATED, target, Map.of("name", "Old"),
                Map.of("name", "New"), "  Name corrected  "));
        AuditLog event = savedEntry();

        actor.setDisplayName("Current Name");
        assertSame(actor, event.getActorUser());
        assertEquals("Original Admin", mapper.toGetAuditLogResponseDto(event).actor().name());
        assertEquals(AuditAction.USER_UPDATED, event.getAction());
        assertEquals(AuditEntityType.USER, event.getEntityType());
        assertEquals(target, event.getEntityId());
        assertEquals("Old", event.getOldValue().path("name").asText());
        assertEquals("New", event.getNewValue().path("name").asText());
        assertEquals("Name corrected", event.getReason());
        assertEquals("192.0.2.11", event.getIpAddress());
        assertNotNull(event.getCorrelationId());
        assertEquals(request.getAttribute(CorrelationIdFilter.ATTRIBUTE), event.getCorrelationId());
        assertNotEquals(request.getHeader("X-Correlation-ID"), event.getCorrelationId().toString());
    }

    @Test
    void explicitNullActorRecordsSystemEventEvenInAuthenticatedContext() {
        setAuthenticatedActor();
        UUID target = UUID.randomUUID();
        service.record(null, AuditEvent.user(AuditAction.USER_CREATED, target, null, Map.of("name", "New"), " "));

        AuditLog event = savedEntry();
        assertNull(event.getActorUser());
        assertNull(event.getActorName());
        assertNull(mapper.toGetAuditLogResponseDto(event).actor());
        assertEquals(target, event.getEntityId());
        assertNull(event.getOldValue());
        assertNull(event.getReason());
        assertNull(event.getCorrelationId());
        assertNull(event.getIpAddress());
        verifyNoInteractions(entityManager);
    }

    @Test
    void explicitActorAndCompetitionIdentifyScopedRoleRevocation() {
        UUID actorId = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        UUID competitionId = UUID.randomUUID();
        var actor = new User();
        actor.setDisplayName("Trusted Actor");
        var competition = new Competition();
        when(entityManager.getReference(User.class, actorId)).thenReturn(actor);
        when(entityManager.getReference(Competition.class, competitionId)).thenReturn(competition);

        service.record(actorId, new AuditEvent(AuditAction.USER_ROLE_REVOKED, AuditEntityType.USER, target,
                competitionId, Map.of("role", "EXPERT", "competitionId", competitionId), null, null));

        AuditLog entry = savedEntry();
        assertSame(actor, entry.getActorUser());
        assertSame(competition, entry.getCompetition());
        assertEquals("Trusted Actor", entry.getActorName());
        assertEquals("EXPERT", entry.getOldValue().path("role").asText());
        assertEquals(competitionId.toString(), entry.getOldValue().path("competitionId").asText());
        assertNull(entry.getNewValue());
    }

    private AppPrincipal setAuthenticatedActor() {
        AppPrincipal principal = mock(AppPrincipal.class);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
        return principal;
    }

    private AuditLog savedEntry() {
        var entry = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(entry.capture());
        return entry.getValue();
    }
}
