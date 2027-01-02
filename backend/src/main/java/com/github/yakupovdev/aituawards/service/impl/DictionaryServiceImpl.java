package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.mapper.DictionaryMapper;
import com.github.yakupovdev.aituawards.model.dto.dictionary.DictionaryDto;
import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import com.github.yakupovdev.aituawards.repository.DictionaryRepository;
import com.github.yakupovdev.aituawards.service.DictionaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DictionaryServiceImpl implements DictionaryService {

    private final DictionaryRepository dictionaryRepository;
    private final DictionaryMapper mapper;

    @Override
    public Optional<UUID> findActivePositionIdByCode(String code) {
        return dictionaryRepository.findByTypeAndCodeAndDeletedFalse(DictionaryType.POSITION, code)
                .map(Dictionary::getId);
    }

    @Override
    public List<DictionaryDto> getActiveEntries(DictionaryType type) {
        return dictionaryRepository.findAllByTypeAndDeletedFalseOrderBySortOrderAscCodeAscIdAsc(type).stream()
                .map(mapper::toDictionaryDto)
                .toList();
    }
}
