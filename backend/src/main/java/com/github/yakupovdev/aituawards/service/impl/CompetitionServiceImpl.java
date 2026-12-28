package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.repository.CompetitionRepository;
import com.github.yakupovdev.aituawards.service.CompetitionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CompetitionServiceImpl implements CompetitionService {

    private final CompetitionRepository competitionRepository;

    @Override
    @Transactional(readOnly = true)
    public void requireExistingCompetition(UUID competitionId) {
        if (!competitionRepository.existsByIdAndDeletedFalse(competitionId)) {
            throw new NotFoundException("Competition not found");
        }
    }
}
