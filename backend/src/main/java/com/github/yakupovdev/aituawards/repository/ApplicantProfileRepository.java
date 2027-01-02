package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.ApplicantProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ApplicantProfileRepository extends JpaRepository<ApplicantProfile, UUID> {

    Optional<ApplicantProfile> findByUserId(UUID userId);
}
