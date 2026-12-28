package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.Nomination;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NominationRepository extends JpaRepository<Nomination, UUID> {
}
