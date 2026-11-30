package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.enums.Role;

import java.util.UUID;

public interface UserAuditLogService {

    void recordChange(UUID targetUserId, Role previousRole, Role newRole,
                      Boolean previousEnabled, Boolean newEnabled);
}
