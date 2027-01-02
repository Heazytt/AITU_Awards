package com.github.yakupovdev.aituawards.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@MappedSuperclass
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class SoftDeletableEntity extends UpdatableEntity {

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted", nullable = false)
    private boolean deleted = false;

    public void softDelete() {
        deleted = true;
        deletedAt = Instant.now();
    }

    public void restore() {
        deleted = false;
        deletedAt = null;
    }
}
