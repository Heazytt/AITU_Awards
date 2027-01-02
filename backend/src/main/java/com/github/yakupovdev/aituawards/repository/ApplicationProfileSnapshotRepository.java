package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.ApplicationProfileSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ApplicationProfileSnapshotRepository extends JpaRepository<ApplicationProfileSnapshot, UUID> {

    Optional<ApplicationProfileSnapshot> findByApplicationId(UUID applicationId);
}
