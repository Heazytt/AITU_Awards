package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.CriterionBlock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CriterionBlockRepository extends JpaRepository<CriterionBlock, UUID> {
}
