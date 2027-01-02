package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto.Block;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto.Node;
import com.github.yakupovdev.aituawards.model.entity.Criterion;
import com.github.yakupovdev.aituawards.model.entity.CriterionBlock;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface CriterionMapper {

    Block toBlock(CriterionBlock block, List<Node> criteria);

    @Mapping(target = "fullCode", expression = "java(criterion.getBlock().getCode() + \".\" + criterion.getCode())")
    Node toNode(Criterion criterion, boolean applicable, List<Node> children);
}
