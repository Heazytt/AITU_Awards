package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.model.entity.UserAuditLog;
import com.github.yakupovdev.aituawards.model.enums.Role;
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
    public void recordChange(UUID targetUserId, Role previousRole, Role newRole,
                             Boolean previousEnabled, Boolean newEnabled) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID actorUserId = authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                ? principal.getUserId() : null;
        auditLogRepository.save(new UserAuditLog(actorUserId, targetUserId,
                previousRole, newRole, previousEnabled, newEnabled));
    }
}
