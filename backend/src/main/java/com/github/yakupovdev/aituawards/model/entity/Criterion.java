package com.github.yakupovdev.aituawards.model.entity;

import com.github.yakupovdev.aituawards.model.enums.ConfirmationSource;
import com.github.yakupovdev.aituawards.model.enums.ScoringType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

@Entity
@Table(name = "criteria")
@Getter
@Setter
@NoArgsConstructor
public class Criterion extends UpdatableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "block_id", nullable = false)
    private CriterionBlock block;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Criterion parent;

    @Column(nullable = false, length = 64)
    private String code;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private LocalizedText title;

    @Enumerated(EnumType.STRING)
    @Column(name = "scoring_type", nullable = false, length = 32)
    private ScoringType scoringType;

    @Column(precision = 5, scale = 2)
    private BigDecimal score;

    @Column(name = "max_score", precision = 5, scale = 2)
    private BigDecimal maxScore;

    @Column(name = "max_count")
    private Integer maxCount;

    @Column(name = "evidence_required", nullable = false)
    private boolean evidenceRequired;

    @Enumerated(EnumType.STRING)
    @Column(name = "confirmation_source", length = 64)
    private ConfirmationSource confirmationSource;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;
}
