package com.github.yakupovdev.aituawards.model.dto.audit.request;

import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.util.UUID;

public record GetAuditLogsRequestDto(
        @Parameter(description = "Type of the affected entity") AuditEntityType entityType,
        @Parameter(description = "UUID of the affected entity") UUID entityId,
        @Parameter(description = "UUID of the user who performed the action") UUID actorId,
        @Parameter(description = "Audit action") AuditAction action,
        @Parameter(description = "UUID of the competition in scope") UUID competitionId,

        @Parameter(description = "Inclusive start time (ISO-8601 timestamp)", example = "2027-01-01T00:00:00Z")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,

        @Parameter(description = "Exclusive end time (ISO-8601 timestamp)", example = "2027-01-02T00:00:00Z")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,

        @Parameter(description = "Zero-based page number", schema = @Schema(defaultValue = "0"))
        @Min(value = 0, message = "Page must be at least 0") Integer page,

        @Parameter(description = "Entries per page", schema = @Schema(defaultValue = "50"))
        @Min(value = 1, message = "Size must be at least 1")
        @Max(value = 100, message = "Size must be at most 100") Integer size
) {
}
