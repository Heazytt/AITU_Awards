package com.github.yakupovdev.aituawards.model.dto.nomination.response;

import com.github.yakupovdev.aituawards.model.enums.ConfirmationSource;
import com.github.yakupovdev.aituawards.model.enums.ScoringType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GetNominationCriteriaResponseDto(
        UUID nominationId,
        UUID ruleSetId,
        int versionNumber,
        int eligibleStartYear,
        int eligibleEndYear,
        List<Block> blocks
) {
    public record Block(UUID id, String code, LocalizedText title, BigDecimal maxScore, int sortOrder,
                        List<Node> criteria) {
    }

    public record Node(UUID id, String code, String fullCode, LocalizedText title, ScoringType scoringType,
                       BigDecimal score, BigDecimal maxScore, Integer maxCount, int sortOrder, boolean evidenceRequired,
                       ConfirmationSource confirmationSource, boolean applicable, List<Node> children) {
    }
}
