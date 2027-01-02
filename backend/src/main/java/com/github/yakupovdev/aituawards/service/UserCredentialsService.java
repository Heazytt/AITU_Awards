package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.auth.PasswordLoginDto;
import com.github.yakupovdev.aituawards.model.dto.auth.response.TemporaryPasswordResponseDto;

import java.util.Optional;
import java.util.UUID;

public interface UserCredentialsService {

    Optional<PasswordLoginDto> findForLogin(String normalizedEmail);

    boolean exists(UUID userId);

    boolean isCurrent(UUID userId, long version);

    // Mutations require an active transaction and the owning user row lock.
    TemporaryPasswordResponseDto create(UUID userId, UUID actorUserId);

    TemporaryPasswordResponseDto reset(UUID userId, UUID actorUserId, String reason);

    void changePassword(UUID userId, Long expectedVersion, String currentPassword, String newPassword);

    void confirmPermanentPassword(UUID userId, long expectedVersion, String currentPassword);
}
