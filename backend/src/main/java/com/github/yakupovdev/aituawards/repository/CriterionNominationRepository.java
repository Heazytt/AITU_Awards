package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.CriterionNomination;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CriterionNominationRepository extends JpaRepository<CriterionNomination, UUID> {
}
