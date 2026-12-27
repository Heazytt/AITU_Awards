package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Competition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CompetitionRepository extends JpaRepository<Competition, UUID> {

    boolean existsByIdAndDeletedFalse(UUID id);
}
