package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationResponseDto;

import java.util.List;
import java.util.UUID;

public interface NominationService {

    List<GetNominationResponseDto> getActiveNominations(UUID competitionId);

    GetNominationCriteriaResponseDto getPublishedCriteria(UUID nominationId);
}
