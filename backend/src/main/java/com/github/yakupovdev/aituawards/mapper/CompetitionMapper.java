package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.competition.response.GetCompetitionResponseDto;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.CompetitionStage;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface CompetitionMapper {

    @Mapping(target = "stages", source = "stages")
    GetCompetitionResponseDto toGetCompetitionResponseDto(Competition competition, List<CompetitionStage> stages);

    @Mapping(target = "type", source = "stageType")
    GetCompetitionResponseDto.Stage toStage(CompetitionStage stage);
}
