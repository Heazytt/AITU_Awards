package com.github.yakupovdev.aituawards.model.dto.nomination.response;

import com.github.yakupovdev.aituawards.model.enums.EligibilityRuleType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record GetNominationResponseDto(
        UUID id,
        String code,
        LocalizedText title,
        LocalizedText description,
        BigDecimal passingScore,
        boolean requiresApplication,
        List<Rule> eligibilityRules
) {
    public record Rule(EligibilityRuleType ruleType, JsonNode params, LocalizedText description, int sortOrder) {
    }
}
