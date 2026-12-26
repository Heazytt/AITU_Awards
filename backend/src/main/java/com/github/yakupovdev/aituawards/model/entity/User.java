package com.github.yakupovdev.aituawards.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_users_microsoft_identity",
                columnNames = {"microsoft_tenant_id", "microsoft_object_id"}
        )
})
@Getter
@Setter
@NoArgsConstructor
public class User extends SoftDeletableEntity {

    @Column(name = "microsoft_tenant_id")
    private UUID microsoftTenantId;

    @Column(name = "microsoft_object_id")
    private UUID microsoftObjectId;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(name = "email", length = 320)
    private String email;

    @Column(name = "blocked", nullable = false)
    private boolean blocked = false;
}
