package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.audit.request.GetAuditLogsRequestDto;
import com.github.yakupovdev.aituawards.model.dto.audit.response.GetAuditLogResponseDto;
import com.github.yakupovdev.aituawards.model.enums.AuthenticationMethod;

import java.util.UUID;

public interface AuditLogService {

    void record(AuditEvent event);

    /** The caller supplies a trusted actor ID. Null records a system action. */
    void record(UUID actorUserId, AuditEvent event);

    void recordLoginSuccess(UUID userId, AuthenticationMethod method);

    void recordLogout(UUID userId);

    PaginationResponseDto<GetAuditLogResponseDto> getAuditLogs(GetAuditLogsRequestDto filters);
}
