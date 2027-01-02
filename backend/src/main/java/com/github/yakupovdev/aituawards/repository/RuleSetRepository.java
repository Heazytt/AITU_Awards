package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.RuleSet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RuleSetRepository extends JpaRepository<RuleSet, UUID> {

    Optional<RuleSet> findFirstByCompetitionIdAndDeletedFalseAndPublishedAtLessThanEqualOrderByVersionNumberDesc(
            UUID competitionId, Instant publishedAt);
}
