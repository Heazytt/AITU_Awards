package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;

import java.util.UUID;

public interface UserAuditLogService {

    void recordStatusChange(UUID targetUserId, Boolean previousEnabled, boolean newEnabled);

    void recordAuthenticationChange(UUID actorUserId, UUID targetUserId, UserAuditAction action);

    void recordRoleChange(UUID actorUserId, UUID targetUserId, UserAuditAction action,
                          Role role, UUID competitionId);
}
