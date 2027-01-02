package com.github.yakupovdev.aituawards.model.dto.audit.response;

import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record GetAuditLogResponseDto(
        UUID id, Instant occurredAt, AuditActorDto actor, AuditAction action, AuditEntityType entityType,
        UUID entityId, UUID competitionId, JsonNode oldValue, JsonNode newValue,
        String reason, String ipAddress, UUID correlationId
) {
}
