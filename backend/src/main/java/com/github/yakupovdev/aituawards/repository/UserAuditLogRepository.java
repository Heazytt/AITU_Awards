package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.UserAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UserAuditLogRepository extends JpaRepository<UserAuditLog, UUID> {
}
