package com.github.yakupovdev.aituawards.model.dto.dictionary;

import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;

import java.util.UUID;

public record DictionaryDto(UUID id, DictionaryType type, String code, LocalizedText title, Integer sortOrder) {
}
