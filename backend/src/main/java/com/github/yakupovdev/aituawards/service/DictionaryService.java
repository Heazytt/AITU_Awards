package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.dictionary.DictionaryDto;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DictionaryService {

    Optional<UUID> findActivePositionIdByCode(String code);

    List<DictionaryDto> getActiveEntries(DictionaryType type);
}
