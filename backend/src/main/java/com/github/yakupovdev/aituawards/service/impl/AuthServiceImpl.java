package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.AuthenticationFailedException;
import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.model.dto.auth.response.TemporaryPasswordResponseDto;
import com.github.yakupovdev.aituawards.model.value.UserEmail;
import com.github.yakupovdev.aituawards.security.PasswordAttemptLimiter;
import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import com.github.yakupovdev.aituawards.service.AuthService;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final AuthenticationManager passwordAuthenticationManager;
    private final PasswordAttemptLimiter attempts;
    private final UserService users;
    private final UserCredentialsService credentials;

    @Override
    public Authentication login(String email, String password, String source) {
        String normalizedEmail = UserEmail.normalize(email);
        attempts.check("login:" + normalizedEmail, source);
        Authentication authentication;
        try {
            authentication = passwordAuthenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, password));
        } catch (AuthenticationServiceException exception) {
            throw exception;
        } catch (AuthenticationException exception) {
            throw invalidLogin();
        }
        PasswordUserPrincipal principal = (PasswordUserPrincipal) authentication.getPrincipal();
        if (!credentials.isCurrent(principal.getUserId(), principal.getCredentialVersion())
                || !users.isActiveUserWithRoles(principal.getUserId())) {
            throw invalidLogin();
        }
        return authentication;
    }

    @Override
    @Transactional
    public TemporaryPasswordResponseDto createCredentials(UUID userId, UUID actorUserId) {
        users.lockCredentialAccount(userId, false);
        return credentials.create(userId, actorUserId);
    }

    @Override
    @Transactional
    public TemporaryPasswordResponseDto resetPassword(UUID userId, UUID actorUserId, String reason) {
        users.lockCredentialAccount(userId, false);
        return credentials.reset(userId, actorUserId, reason);
    }

    @Override
    @Transactional
    public void changePassword(UUID userId, Long credentialVersion, String currentPassword,
                               String newPassword, String source) {
        if (newPassword.length() < 15 || newPassword.length() > 128) {
            throw new BadRequestException("New password must be between 15 and 128 characters");
        }
        attempts.check("confirm:" + userId, source);
        users.lockCredentialAccount(userId, true);
        credentials.changePassword(userId, credentialVersion, currentPassword, newPassword);
    }

    @Override
    @Transactional
    public void confirmMicrosoftLink(UUID userId, long credentialVersion, String currentPassword, String source) {
        attempts.check("confirm:" + userId, source);
        users.lockCredentialAccount(userId, true);
        users.requireUnlinkedMicrosoftAccount(userId);
        credentials.confirmPermanentPassword(userId, credentialVersion, currentPassword);
    }

    private AuthenticationFailedException invalidLogin() {
        return new AuthenticationFailedException("Invalid email or password");
    }
}
