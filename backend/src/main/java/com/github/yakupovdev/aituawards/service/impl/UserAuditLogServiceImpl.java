package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.model.entity.UserAuditLog;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;
import com.github.yakupovdev.aituawards.repository.UserAuditLogRepository;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserAuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserAuditLogServiceImpl implements UserAuditLogService {

    private final UserAuditLogRepository auditLogRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordStatusChange(UUID targetUserId, Boolean previousEnabled, boolean newEnabled) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID actorUserId = authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof UserPrincipal principal
                ? principal.getUserId() : null;
        auditLogRepository.save(new UserAuditLog(actorUserId, targetUserId, null, null, previousEnabled, newEnabled));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordRoleChange(UUID actorUserId, UUID targetUserId, UserAuditAction action,
                                 Role role, UUID competitionId) {
        auditLogRepository.save(new UserAuditLog(actorUserId, targetUserId, action, role, competitionId));
    }
}
