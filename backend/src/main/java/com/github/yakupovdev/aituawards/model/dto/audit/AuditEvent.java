package com.github.yakupovdev.aituawards.model.dto.audit;

import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;

import java.util.UUID;

/** Values are explicit snapshots of audit-safe fields. */
public record AuditEvent(
        AuditAction action, AuditEntityType entityType, UUID entityId, UUID competitionId,
        Object oldValue, Object newValue, String reason
) {
    public static AuditEvent user(AuditAction action, UUID userId, Object oldValue, Object newValue, String reason) {
        return new AuditEvent(action, AuditEntityType.USER, userId, null, oldValue, newValue, reason);
    }
}
