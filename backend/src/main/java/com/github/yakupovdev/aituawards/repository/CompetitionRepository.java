package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStageType;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface CompetitionRepository extends JpaRepository<Competition, UUID> {

    boolean existsByIdAndDeletedFalse(UUID id);

    boolean existsByIdAndStatusAndDeletedFalse(UUID id, CompetitionStatus status);

    @Query("""
            select competition from Competition competition
            left join competition.stages submission
                on submission.stageType = :stageType
                and submission.startsAt <= :now and submission.endsAt > :now
            where competition.status = :status and competition.deleted = false
            order by case when submission.id is null then 1 else 0 end,
                competition.startYear desc, competition.endYear desc,
                competition.createdAt desc, competition.id desc
            """)
    List<Competition> findCurrentCandidates(CompetitionStatus status, CompetitionStageType stageType,
                                            Instant now, Pageable pageable);
}
