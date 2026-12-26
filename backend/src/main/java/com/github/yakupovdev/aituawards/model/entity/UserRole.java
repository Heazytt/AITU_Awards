package com.github.yakupovdev.aituawards.model.entity;

import com.github.yakupovdev.aituawards.model.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "user_roles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserRole extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32, updatable = false)
    private Role role;

    @Column(name = "competition_id", updatable = false)
    private UUID competitionId;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    public UserRole(UUID userId, Role role, UUID competitionId, UUID createdBy) {
        this.userId = userId;
        this.role = role;
        this.competitionId = competitionId;
        this.createdBy = createdBy;
    }
}
