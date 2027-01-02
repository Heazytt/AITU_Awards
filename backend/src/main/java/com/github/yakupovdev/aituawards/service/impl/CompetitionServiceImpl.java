package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.CompetitionMapper;
import com.github.yakupovdev.aituawards.model.dto.competition.response.GetCompetitionResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationResponseDto;
import com.github.yakupovdev.aituawards.model.entity.CompetitionStage;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStageType;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStatus;
import com.github.yakupovdev.aituawards.repository.CompetitionRepository;
import com.github.yakupovdev.aituawards.service.CompetitionService;
import com.github.yakupovdev.aituawards.service.NominationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CompetitionServiceImpl implements CompetitionService {

    private final CompetitionRepository competitionRepository;
    private final CompetitionMapper competitionMapper;
    private final NominationService nominationService;

    @Override
    @Transactional(readOnly = true)
    public void requireExistingCompetition(UUID competitionId) {
        if (!competitionRepository.existsByIdAndDeletedFalse(competitionId)) {
            throw new NotFoundException("Competition not found");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public GetCompetitionResponseDto getCurrentCompetition() {
        var competition = competitionRepository.findCurrentCandidates(CompetitionStatus.PUBLISHED,
                        CompetitionStageType.SUBMISSION, Instant.now(), PageRequest.ofSize(1))
                .stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Published competition not found"));
        var stages = competition.getStages().stream()
                .sorted(Comparator.comparing(CompetitionStage::getStartsAt).thenComparing(CompetitionStage::getStageType))
                .toList();
        return competitionMapper.toGetCompetitionResponseDto(competition, stages);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GetNominationResponseDto> getPublishedNominations(UUID competitionId) {
        if (!competitionRepository.existsByIdAndStatusAndDeletedFalse(competitionId, CompetitionStatus.PUBLISHED)) {
            throw new NotFoundException("Published competition not found");
        }
        return nominationService.getActiveNominations(competitionId);
    }
}
