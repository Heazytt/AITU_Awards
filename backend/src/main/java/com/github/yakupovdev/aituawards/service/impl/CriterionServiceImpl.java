package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.mapper.CriterionMapper;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto.Block;
import com.github.yakupovdev.aituawards.model.dto.nomination.response.GetNominationCriteriaResponseDto.Node;
import com.github.yakupovdev.aituawards.model.entity.CriterionBlock;
import com.github.yakupovdev.aituawards.repository.CriterionRepository;
import com.github.yakupovdev.aituawards.repository.CriterionRepository.CriterionMatch;
import com.github.yakupovdev.aituawards.service.CriterionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CriterionServiceImpl implements CriterionService {

    private final CriterionRepository criterionRepository;
    private final CriterionMapper criterionMapper;

    @Override
    @Transactional(readOnly = true)
    public List<Block> getBlocksWithApplicableCriteria(UUID ruleSetId, UUID nominationId) {
        Map<CriterionBlock, List<CriterionMatch>> rootsByBlock = new LinkedHashMap<>();
        Map<UUID, List<CriterionMatch>> childrenByParentId = new HashMap<>();
        for (CriterionMatch match : criterionRepository.findByRuleSetIdWithApplicability(ruleSetId, nominationId)) {
            if (match.getParentId() == null) {
                rootsByBlock.computeIfAbsent(match.getCriterion().getBlock(), block -> new ArrayList<>()).add(match);
            } else {
                childrenByParentId.computeIfAbsent(match.getParentId(), id -> new ArrayList<>()).add(match);
            }
        }

        List<Block> blocks = new ArrayList<>();
        rootsByBlock.forEach((block, roots) -> {
            List<Node> criteria = buildTree(roots, childrenByParentId);
            if (!criteria.isEmpty()) {
                blocks.add(criterionMapper.toBlock(block, criteria));
            }
        });
        return blocks;
    }

    private List<Node> buildTree(List<CriterionMatch> matches, Map<UUID, List<CriterionMatch>> childrenByParentId) {
        List<Node> nodes = new ArrayList<>();
        for (CriterionMatch match : matches) {
            var criterion = match.getCriterion();
            var children = buildTree(childrenByParentId.getOrDefault(criterion.getId(), List.of()), childrenByParentId);
            if (match.isApplicable() || !children.isEmpty()) {
                nodes.add(criterionMapper.toNode(criterion, match.isApplicable(), children));
            }
        }
        return nodes;
    }
}
