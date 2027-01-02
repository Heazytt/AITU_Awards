package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.dictionary.DictionaryDto;
import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface DictionaryMapper {

    DictionaryDto toDictionaryDto(Dictionary dictionary);
}
