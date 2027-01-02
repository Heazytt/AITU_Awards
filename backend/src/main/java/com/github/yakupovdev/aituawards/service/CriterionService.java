package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto.Block;

import java.util.List;
import java.util.UUID;

public interface CriterionService {

    List<Block> getBlocksWithApplicableCriteria(UUID ruleSetId, UUID nominationId);
}
