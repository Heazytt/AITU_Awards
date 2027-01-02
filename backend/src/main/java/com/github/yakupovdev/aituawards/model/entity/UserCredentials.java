package com.github.yakupovdev.aituawards.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "user_credentials")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserCredentials extends UpdatableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    private User user;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @Column(name = "temporary_password_expires_at")
    private Instant temporaryPasswordExpiresAt;

    @Column(name = "credential_version", nullable = false)
    private long credentialVersion;

    public UserCredentials(User user, String passwordHash, Instant now, Instant expiresAt) {
        this.user = user;
        replacePassword(passwordHash, now, expiresAt);
    }

    public void replacePassword(String passwordHash, Instant now, Instant expiresAt) {
        this.passwordHash = passwordHash;
        this.passwordChangedAt = now;
        this.temporaryPasswordExpiresAt = expiresAt;
        this.mustChangePassword = expiresAt != null;
        this.credentialVersion++;
    }
}
