package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByMicrosoftTenantIdAndMicrosoftObjectId(
            UUID microsoftTenantId, UUID microsoftObjectId
    );

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("select u.role from User u where u.id = :id and u.blocked = false and u.deleted = false")
    Optional<Role> findActiveRoleById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.role = :role and u.blocked = false and u.deleted = false order by u.id")
    List<User> findActiveByRoleForUpdate(@Param("role") Role role);
}
