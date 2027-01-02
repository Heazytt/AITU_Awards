package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Criterion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface CriterionRepository extends JpaRepository<Criterion, UUID> {

    @Query("""
            select criterion as criterion, criterion.parent.id as parentId,
                case when applicability.id is null then false else true end as applicable
            from Criterion criterion
            join fetch criterion.block block
            left join CriterionNomination applicability
                on applicability.criterion = criterion and applicability.nomination.id = :nominationId
            where block.ruleSet.id = :ruleSetId
            order by block.sortOrder, block.code, criterion.sortOrder, criterion.code
            """)
    List<CriterionMatch> findByRuleSetIdWithApplicability(UUID ruleSetId, UUID nominationId);

    interface CriterionMatch {

        Criterion getCriterion();

        UUID getParentId();

        boolean isApplicable();
    }
}
