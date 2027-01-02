package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.NominationMapper;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationResponseDto;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStatus;
import com.github.yakupovdev.aituawards.repository.NominationRepository;
import com.github.yakupovdev.aituawards.service.NominationService;
import com.github.yakupovdev.aituawards.service.RuleSetService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NominationServiceImpl implements NominationService {

    private final NominationRepository nominationRepository;
    private final NominationMapper nominationMapper;
    private final RuleSetService ruleSetService;

    @Override
    @Transactional(readOnly = true)
    public List<GetNominationResponseDto> getActiveNominations(UUID competitionId) {
        return nominationRepository.findActiveWithRulesByCompetitionId(competitionId).stream()
                .map(nominationMapper::toGetNominationResponseDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public GetNominationCriteriaResponseDto getPublishedCriteria(UUID nominationId) {
        UUID competitionId = nominationRepository.findCompetitionIdByActiveNominationAndCompetitionStatus(
                        nominationId, CompetitionStatus.PUBLISHED)
                .orElseThrow(() -> new NotFoundException("Published nomination not found"));
        return ruleSetService.getPublishedCriteria(competitionId, nominationId);
    }
}
