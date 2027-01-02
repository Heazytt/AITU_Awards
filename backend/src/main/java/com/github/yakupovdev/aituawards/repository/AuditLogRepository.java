package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {

    @Override
    @EntityGraph(attributePaths = {"actorUser", "competition"})
    Page<AuditLog> findAll(Specification<AuditLog> specification, Pageable pageable);
}
