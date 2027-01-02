package com.github.yakupovdev.aituawards.model.dto.competition.response;

import com.github.yakupovdev.aituawards.model.enums.CompetitionStageType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GetCompetitionResponseDto(
        UUID id,
        LocalizedText title,
        int startYear,
        int endYear,
        List<Stage> stages
) {
    public record Stage(CompetitionStageType type, Instant startsAt, Instant endsAt) {
    }
}
