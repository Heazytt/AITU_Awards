package com.github.yakupovdev.aituawards.model.entity;

import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private User actorUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_user_id", nullable = false)
    private User targetUser;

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

    @Enumerated(EnumType.STRING)
    @Column(name = "action", length = 32)
    private UserAuditAction action;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id")
    private Competition competition;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    public UserAuditLog(User actorUser, User targetUser,
                        Role previousRole, Role newRole,
                        Boolean previousEnabled, Boolean newEnabled) {
        this.actorUser = actorUser;
        this.targetUser = targetUser;
        this.previousRole = previousRole;
        this.newRole = newRole;
        this.previousEnabled = previousEnabled;
        this.newEnabled = newEnabled;
    }

    public UserAuditLog(User actorUser, User targetUser, UserAuditAction action,
                        Role role, Competition competition) {
        this(actorUser, targetUser, action == UserAuditAction.ROLE_REVOKED ? role : null,
                action == UserAuditAction.ROLE_GRANTED ? role : null, null, null);
        this.action = action;
        this.competition = competition;
    }

    @PrePersist
    private void onCreate() {
        occurredAt = Instant.now();
    }
}
