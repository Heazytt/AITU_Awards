package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.RuleSetMapper;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto;
import com.github.yakupovdev.aituawards.repository.RuleSetRepository;
import com.github.yakupovdev.aituawards.service.CriterionService;
import com.github.yakupovdev.aituawards.service.RuleSetService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RuleSetServiceImpl implements RuleSetService {

    private final RuleSetRepository ruleSetRepository;
    private final RuleSetMapper ruleSetMapper;
    private final CriterionService criterionService;

    @Override
    @Transactional(readOnly = true)
    public GetNominationCriteriaResponseDto getPublishedCriteria(UUID competitionId, UUID nominationId) {
        var ruleSet = ruleSetRepository
                .findFirstByCompetitionIdAndDeletedFalseAndPublishedAtLessThanEqualOrderByVersionNumberDesc(
                        competitionId, Instant.now())
                .orElseThrow(() -> new NotFoundException("Published rule set not found"));
        var blocks = criterionService.getBlocksWithApplicableCriteria(ruleSet.getId(), nominationId);
        return ruleSetMapper.toGetNominationCriteriaResponseDto(ruleSet, nominationId, blocks);
    }
}
