package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto;

import java.util.UUID;

public interface RuleSetService {

    GetNominationCriteriaResponseDto getPublishedCriteria(UUID competitionId, UUID nominationId);
}
