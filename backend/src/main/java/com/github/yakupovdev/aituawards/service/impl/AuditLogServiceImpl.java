package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.mapper.AuditLogMapper;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.audit.request.GetAuditLogsRequestDto;
import com.github.yakupovdev.aituawards.model.dto.audit.response.GetAuditLogResponseDto;
import com.github.yakupovdev.aituawards.model.entity.AuditLog;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuthenticationMethod;
import com.github.yakupovdev.aituawards.repository.AuditLogRepository;
import com.github.yakupovdev.aituawards.repository.specification.AuditLogSpecifications;
import com.github.yakupovdev.aituawards.security.CorrelationIdFilter;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private final AuditLogRepository repository;
    private final EntityManager entityManager;
    private final ObjectMapper json;
    private final AuditLogMapper mapper;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEvent event) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID actorId = authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AppPrincipal principal ? principal.getUserId() : null;
        append(actorId, event);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actorUserId, AuditEvent event) {
        append(actorUserId, event);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginSuccess(UUID userId, AuthenticationMethod method) {
        append(userId, AuditEvent.user(AuditAction.LOGIN_SUCCESS, userId, null, Map.of("method", method), null));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLogout(UUID userId) {
        append(userId, AuditEvent.user(AuditAction.LOGOUT, userId, null, null, null));
    }

    @Override
    @Transactional(readOnly = true)
    public PaginationResponseDto<GetAuditLogResponseDto> getAuditLogs(GetAuditLogsRequestDto filters) {
        if (filters.from() != null && filters.to() != null && filters.from().isAfter(filters.to())) {
            throw new BadRequestException("The from timestamp must be at or before the to timestamp");
        }
        int page = filters.page() == null ? 0 : filters.page();
        int size = filters.size() == null ? 50 : filters.size();
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Invalid pagination parameters");
        }
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt", "id"));
        return PaginationResponseDto.from(repository.findAll(AuditLogSpecifications.matching(filters), pageable),
                mapper::toGetAuditLogResponseDto);
    }

    private void append(UUID actorId, AuditEvent event) {
        User actor = actorId == null ? null : entityManager.getReference(User.class, actorId);
        Competition competition = event.competitionId() == null ? null
                : entityManager.getReference(Competition.class, event.competitionId());
        HttpServletRequest request = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
        String ip = request == null ? null : request.getRemoteAddr();
        UUID correlationId = request == null ? null : (UUID) request.getAttribute(CorrelationIdFilter.ATTRIBUTE);
        String reason = StringUtils.hasText(event.reason()) ? event.reason().strip() : null;

        repository.save(new AuditLog(event, actor, competition, snapshot(event.oldValue()), snapshot(event.newValue()),
                reason, ip, correlationId));
    }

    private JsonNode snapshot(Object value) {
        return value == null ? null : json.valueToTree(value);
    }
}
