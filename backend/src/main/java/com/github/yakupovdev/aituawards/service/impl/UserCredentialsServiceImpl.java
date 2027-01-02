package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.AuthenticationFailedException;
import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.DatabaseConstraints;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.auth.PasswordLoginDto;
import com.github.yakupovdev.aituawards.model.dto.auth.response.TemporaryPasswordResponseDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.entity.UserCredentials;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.repository.UserCredentialsRepository;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserCredentialsServiceImpl implements UserCredentialsService {

    private final UserCredentialsRepository repository;
    private final EntityManager entityManager;
    private final AuditLogService audit;
    private final PasswordEncoder encoder;
    private final Duration temporaryPasswordTtl;
    private final SecureRandom random = new SecureRandom();

    public UserCredentialsServiceImpl(UserCredentialsRepository repository, EntityManager entityManager,
                                      AuditLogService audit, PasswordEncoder encoder,
                                      @Value("${app.auth.temporary-password-ttl}") Duration temporaryPasswordTtl) {
        if (temporaryPasswordTtl.compareTo(Duration.ofSeconds(1)) < 0) {
            throw new IllegalArgumentException("Temporary password TTL must be at least one second");
        }
        this.repository = repository;
        this.entityManager = entityManager;
        this.audit = audit;
        this.encoder = encoder;
        this.temporaryPasswordTtl = temporaryPasswordTtl;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PasswordLoginDto> findForLogin(String normalizedEmail) {
        return repository.findForLogin(normalizedEmail).map(credentials -> {
            User user = credentials.getUser();
            return new PasswordLoginDto(user.getId(), user.getEmail(), credentials.getPasswordHash(),
                    credentials.getCredentialVersion(), credentials.isMustChangePassword(), isUnexpired(credentials));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(UUID userId) {
        return repository.existsByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isCurrent(UUID userId, long version) {
        return repository.isCurrent(userId, version, Instant.now());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TemporaryPasswordResponseDto create(UUID userId, UUID actorUserId) {
        if (exists(userId)) {
            throw new ConflictException("Local credentials already exist");
        }
        String password = generatePassword();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(temporaryPasswordTtl);
        var credentials = new UserCredentials(entityManager.getReference(User.class, userId),
                encoder.encode(password), now, expiresAt);
        try {
            repository.saveAndFlush(credentials);
        } catch (DataIntegrityViolationException exception) {
            if ("uk_user_credentials_user".equals(DatabaseConstraints.violatedConstraint(exception))) {
                throw new ConflictException("Local credentials already exist", exception);
            }
            throw exception;
        }
        audit.record(actorUserId, AuditEvent.user(AuditAction.USER_CREDENTIALS_CREATED, userId,
                null, passwordMetadata(credentials), null));
        return new TemporaryPasswordResponseDto(password, expiresAt);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TemporaryPasswordResponseDto reset(UUID userId, UUID actorUserId, String reason) {
        UserCredentials credentials = requireCredentials(userId);
        String password = generatePassword();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(temporaryPasswordTtl);
        var previous = passwordMetadata(credentials);
        credentials.replacePassword(encoder.encode(password), now, expiresAt);
        audit.record(actorUserId, AuditEvent.user(AuditAction.USER_PASSWORD_RESET, userId,
                previous, passwordMetadata(credentials), reason));
        return new TemporaryPasswordResponseDto(password, expiresAt);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void changePassword(UUID userId, Long expectedVersion, String currentPassword, String newPassword) {
        UserCredentials credentials = requireCredentials(userId);
        verifyPassword(credentials, expectedVersion, currentPassword);
        if (newPassword.equals(currentPassword)) {
            throw new BadRequestException("New password must differ from the current password");
        }

        var previous = passwordMetadata(credentials);
        credentials.replacePassword(encoder.encode(newPassword), Instant.now(), null);
        audit.record(userId, AuditEvent.user(AuditAction.USER_PASSWORD_CHANGED, userId,
                previous, passwordMetadata(credentials), null));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public void confirmPermanentPassword(UUID userId, long expectedVersion, String currentPassword) {
        UserCredentials credentials = requireCredentials(userId);
        if (credentials.isMustChangePassword()) {
            throw new ForbiddenException("Change your temporary password first");
        }
        verifyPassword(credentials, expectedVersion, currentPassword);
    }

    private PasswordMetadata passwordMetadata(UserCredentials credentials) {
        return new PasswordMetadata(credentials.getCredentialVersion(), credentials.isMustChangePassword(),
                credentials.getPasswordChangedAt());
    }

    private record PasswordMetadata(long credentialVersion, boolean mustChangePassword, Instant passwordChangedAt) {
    }

    private UserCredentials requireCredentials(UUID userId) {
        return repository.findByUserId(userId)
                .orElseThrow(() -> new NotFoundException("Local credentials not found"));
    }

    private void verifyPassword(UserCredentials credentials, Long expectedVersion, String password) {
        if ((expectedVersion != null && expectedVersion != credentials.getCredentialVersion())
                || !isUnexpired(credentials) || !encoder.matches(password, credentials.getPasswordHash())) {
            throw new AuthenticationFailedException("Current password could not be verified");
        }
    }

    private boolean isUnexpired(UserCredentials credentials) {
        Instant expiresAt = credentials.getTemporaryPasswordExpiresAt();
        return expiresAt == null || expiresAt.isAfter(Instant.now());
    }

    private String generatePassword() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
