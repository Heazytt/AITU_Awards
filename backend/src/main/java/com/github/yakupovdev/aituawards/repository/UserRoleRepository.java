package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.UserRole;
import com.github.yakupovdev.aituawards.model.enums.Role;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRole, UUID> {

    @EntityGraph(attributePaths = {"user", "competition"})
    List<UserRole> findByUser_IdOrderByCreatedAtAscIdAsc(UUID userId);

    @EntityGraph(attributePaths = {"user", "competition"})
    List<UserRole> findByUser_IdInOrderByCreatedAtAscIdAsc(Collection<UUID> userIds);

    @EntityGraph(attributePaths = {"user", "competition"})
    Optional<UserRole> findByIdAndUser_Id(UUID id, UUID userId);

    boolean existsByUser_IdAndRoleAndCompetition_Id(UUID userId, Role role, UUID competitionId);

    // The lock key is shared by all transactions that may reduce the active global admin set.
    @Query(value = "select 1 from pg_advisory_xact_lock(172376103, 1)", nativeQuery = true)
    int lockAdminChanges();
}
