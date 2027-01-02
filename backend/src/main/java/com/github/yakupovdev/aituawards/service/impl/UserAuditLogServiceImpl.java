package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.entity.UserAuditLog;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;
import com.github.yakupovdev.aituawards.repository.UserAuditLogRepository;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.service.UserAuditLogService;
import jakarta.persistence.EntityManager;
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
    private final EntityManager entityManager;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordStatusChange(UUID targetUserId, Boolean previousEnabled, boolean newEnabled) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UUID actorUserId = authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AppPrincipal principal
                ? principal.getUserId() : null;
        User actor = userReference(actorUserId);
        User target = entityManager.getReference(User.class, targetUserId);
        auditLogRepository.save(new UserAuditLog(actor, target, null, null, previousEnabled, newEnabled));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordRoleChange(UUID actorUserId, UUID targetUserId, UserAuditAction action,
                                 Role role, UUID competitionId) {
        User actor = userReference(actorUserId);
        User target = entityManager.getReference(User.class, targetUserId);
        Competition competition = competitionId == null ? null : entityManager.getReference(Competition.class, competitionId);
        auditLogRepository.save(new UserAuditLog(actor, target, action, role, competition));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAuthenticationChange(UUID actorUserId, UUID targetUserId, UserAuditAction action) {
        recordRoleChange(actorUserId, targetUserId, action, null, null);
    }

    private User userReference(UUID userId) {
        return userId == null ? null : entityManager.getReference(User.class, userId);
    }
}
