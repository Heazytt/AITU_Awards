package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Criterion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CriterionRepository extends JpaRepository<Criterion, UUID> {
}
