package com.github.yakupovdev.aituawards.repository.specification;

import com.github.yakupovdev.aituawards.model.dto.audit.request.GetAuditLogsRequestDto;
import com.github.yakupovdev.aituawards.model.entity.AuditLog;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuditLogSpecifications {

    public static Specification<AuditLog> matching(GetAuditLogsRequestDto filters) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filters.entityType() != null) {
                predicates.add(builder.equal(root.get("entityType"), filters.entityType()));
            }
            if (filters.entityId() != null) {
                predicates.add(builder.equal(root.get("entityId"), filters.entityId()));
            }
            if (filters.actorId() != null) {
                predicates.add(builder.equal(root.get("actorUser").get("id"), filters.actorId()));
            }
            if (filters.action() != null) {
                predicates.add(builder.equal(root.get("action"), filters.action()));
            }
            if (filters.competitionId() != null) {
                predicates.add(builder.equal(root.get("competition").get("id"), filters.competitionId()));
            }
            if (filters.from() != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("occurredAt"), filters.from()));
            }
            if (filters.to() != null) {
                predicates.add(builder.lessThan(root.get("occurredAt"), filters.to()));
            }
            return builder.and(predicates);
        };
    }
}
