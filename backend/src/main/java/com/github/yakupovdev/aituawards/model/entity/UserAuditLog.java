package com.github.yakupovdev.aituawards.model.entity;

import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_audit_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAuditLog {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Column(name = "target_user_id", nullable = false)
    private UUID targetUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_role", length = 32)
    private Role previousRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_role", length = 32)
    private Role newRole;

    @Column(name = "previous_enabled")
    private Boolean previousEnabled;

    @Column(name = "new_enabled")
    private Boolean newEnabled;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    public UserAuditLog(UUID actorUserId, UUID targetUserId,
                        Role previousRole, Role newRole,
                        Boolean previousEnabled, Boolean newEnabled) {
        this.actorUserId = actorUserId;
        this.targetUserId = targetUserId;
        this.previousRole = previousRole;
        this.newRole = newRole;
        this.previousEnabled = previousEnabled;
        this.newEnabled = newEnabled;
    }

    @PrePersist
    private void onCreate() {
        occurredAt = Instant.now();
    }
}
