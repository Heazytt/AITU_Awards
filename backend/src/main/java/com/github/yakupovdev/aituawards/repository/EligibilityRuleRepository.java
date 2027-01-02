package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.EligibilityRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EligibilityRuleRepository extends JpaRepository<EligibilityRule, UUID> {
}
