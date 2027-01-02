package com.github.yakupovdev.aituawards.repository;

import com.github.yakupovdev.aituawards.model.entity.UserCredentials;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserCredentialsRepository extends JpaRepository<UserCredentials, UUID> {

    boolean existsByUserId(UUID userId);

    Optional<UserCredentials> findByUserId(UUID userId);

    @Query("""
            select c from UserCredentials c join fetch c.user u
            where lower(u.email) = :email and u.blocked = false and u.deleted = false
            """)
    Optional<UserCredentials> findForLogin(String email);

    @Query("""
            select count(c) > 0 from UserCredentials c
            where c.user.id = :userId and c.credentialVersion = :version
              and (c.temporaryPasswordExpiresAt is null or c.temporaryPasswordExpiresAt > :now)
            """)
    boolean isCurrent(UUID userId, long version, Instant now);
}
