package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto.Block;
import com.github.yakupovdev.aituawards.model.entity.RuleSet;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;
import java.util.UUID;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface RuleSetMapper {

    @Mapping(target = "ruleSetId", source = "ruleSet.id")
    GetNominationCriteriaResponseDto toGetNominationCriteriaResponseDto(RuleSet ruleSet, UUID nominationId,
                                                                      List<Block> blocks);
}
