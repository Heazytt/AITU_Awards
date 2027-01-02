package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.competition.response.GetCompetitionResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationResponseDto;

import java.util.List;
import java.util.UUID;

public interface CompetitionService {

    void requireExistingCompetition(UUID competitionId);

    GetCompetitionResponseDto getCurrentCompetition();

    List<GetNominationResponseDto> getPublishedNominations(UUID competitionId);
}
