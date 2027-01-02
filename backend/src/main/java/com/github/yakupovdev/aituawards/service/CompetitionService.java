package com.github.yakupovdev.aituawards.service;

import java.util.UUID;

public interface CompetitionService {

    void requireExistingCompetition(UUID competitionId);
}
