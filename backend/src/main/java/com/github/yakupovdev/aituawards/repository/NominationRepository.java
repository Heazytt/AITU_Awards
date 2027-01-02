package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Nomination;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NominationRepository extends JpaRepository<Nomination, UUID> {

    @Query("""
            select nomination from Nomination nomination
            join fetch nomination.dictionary dictionary
            left join fetch nomination.eligibilityRules
            where nomination.competition.id = :competitionId and nomination.deleted = false
            order by dictionary.sortOrder, dictionary.code, nomination.id
            """)
    List<Nomination> findActiveWithRulesByCompetitionId(UUID competitionId);

    @Query("""
            select competition.id from Nomination nomination
            join nomination.competition competition
            where nomination.id = :nominationId and nomination.deleted = false
                and competition.deleted = false and competition.status = :status
            """)
    Optional<UUID> findCompetitionIdByActiveNominationAndCompetitionStatus(UUID nominationId,
                                                                           CompetitionStatus status);
}
