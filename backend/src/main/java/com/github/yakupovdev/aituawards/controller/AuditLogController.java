package com.github.yakupovdev.aituawards.controller;

import com.github.yakupovdev.aituawards.model.dto.ErrorResponseDto;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.audit.request.GetAuditLogsRequestDto;
import com.github.yakupovdev.aituawards.model.dto.audit.response.GetAuditLogResponseDto;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Audit log", description = "Application audit history")
@SecurityRequirement(name = "sessionCookie")
public class AuditLogController {

    private final AuditLogService audit;

    @Operation(summary = "List audit entries",
            description = "Global ADMIN only. All filters are optional. The period includes from and excludes to. "
                    + "Entries are ordered by occurredAt DESC, then id DESC. Page defaults to 0 and size to 50, "
                    + "with a maximum size of 100.")
    @ApiResponse(responseCode = "200", description = "Paginated audit entries")
    @ApiResponse(responseCode = "400", description = "Invalid filter, time range or pagination",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "403", description = "Global ADMIN role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @GetMapping("/audit-log")
    public ResponseEntity<PaginationResponseDto<GetAuditLogResponseDto>> getAuditLogs(
            @Valid @ParameterObject @ModelAttribute GetAuditLogsRequestDto filters) {
        return ResponseEntity.ok(audit.getAuditLogs(filters));
    }
}
