package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationResponseDto;
import com.github.yakupovdev.aituawards.model.entity.EligibilityRule;
import com.github.yakupovdev.aituawards.model.entity.Nomination;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface NominationMapper {

    @Mapping(target = "code", source = "dictionary.code")
    GetNominationResponseDto toGetNominationResponseDto(Nomination nomination);

    GetNominationResponseDto.Rule toRule(EligibilityRule rule);
}
