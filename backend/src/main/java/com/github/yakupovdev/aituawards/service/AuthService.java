package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.auth.response.TemporaryPasswordResponseDto;
import org.springframework.security.core.Authentication;

import java.util.UUID;

public interface AuthService {

    Authentication login(String email, String password, String source);

    TemporaryPasswordResponseDto createCredentials(UUID userId, UUID actorUserId);

    TemporaryPasswordResponseDto resetPassword(UUID userId, UUID actorUserId, String reason);

    void changePassword(UUID userId, Long credentialVersion, String currentPassword, String newPassword, String source);

    void confirmMicrosoftLink(UUID userId, long credentialVersion, String currentPassword, String source);
}
