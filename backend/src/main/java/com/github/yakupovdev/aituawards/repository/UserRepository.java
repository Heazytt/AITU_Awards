package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByMicrosoftTenantIdAndMicrosoftObjectId(
            UUID microsoftTenantId, UUID microsoftObjectId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = :email")
    Optional<User> findByEmailForUpdate(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(UUID id);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

    @Query("""
            select count(u) > 0 from User u
            where u.id = :id and u.blocked = false and u.deleted = false
              and exists (select 1 from UserRole r where r.userId = u.id)
            """)
    boolean existsActiveUserWithRoles(UUID id);

    @Query("""
            select count(u) > 0 from User u
            where u.id = :id and u.blocked = false and u.deleted = false
              and exists (select 1 from UserRole r
                          where r.userId = u.id and r.role = :role and r.competitionId is null)
            """)
    boolean existsActiveUserWithGlobalRole(UUID id, Role role);

    boolean existsByIdAndDeletedFalse(UUID id);

    @Query("""
            select exists (
                select 1 from User u
                where u.id <> :id and u.blocked = false and u.deleted = false
                  and exists (select 1 from UserRole r
                              where r.userId = u.id and r.role = :role and r.competitionId is null)
            )
            """)
    boolean existsOtherActiveUserWithGlobalRole(UUID id, Role role);
}
