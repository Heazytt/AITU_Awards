package com.github.yakupovdev.aituawards.model.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "criterion_nominations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CriterionNomination extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "criterion_id", nullable = false, updatable = false)
    private Criterion criterion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nomination_id", nullable = false, updatable = false)
    private Nomination nomination;

    public CriterionNomination(Criterion criterion, Nomination nomination) {
        this.criterion = criterion;
        this.nomination = nomination;
    }
}
