package com.github.yakupovdev.aituawards.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "rule_sets")
@Getter
@Setter
@NoArgsConstructor
public class RuleSet extends SoftDeletableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "competition_id", nullable = false)
    private Competition competition;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "eligible_start_year", nullable = false)
    private Integer eligibleStartYear;

    @Column(name = "eligible_end_year", nullable = false)
    private Integer eligibleEndYear;

    @Column(name = "published_at")
    private Instant publishedAt;
}
