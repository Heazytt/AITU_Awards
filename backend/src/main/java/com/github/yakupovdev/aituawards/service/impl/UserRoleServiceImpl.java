package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.DatabaseConstraints;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserRoleMapper;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.entity.UserRole;
import com.github.yakupovdev.aituawards.model.enums.UserAuditAction;
import com.github.yakupovdev.aituawards.repository.UserRoleRepository;
import com.github.yakupovdev.aituawards.service.CompetitionService;
import com.github.yakupovdev.aituawards.service.UserAuditLogService;
import com.github.yakupovdev.aituawards.service.UserRoleService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserRoleServiceImpl implements UserRoleService {

    private final UserRoleRepository repository;
    private final UserRoleMapper mapper;
    private final UserAuditLogService auditLogService;
    private final CompetitionService competitionService;
    private final EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    public List<UserRoleDto> getRoles(UUID userId) {
        return repository.findByUser_IdOrderByCreatedAtAscIdAsc(userId)
                .stream().map(mapper::toUserRoleDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, List<UserRoleDto>> getRolesByUserIds(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return repository.findByUser_IdInOrderByCreatedAtAscIdAsc(userIds)
                .stream().map(mapper::toUserRoleDto)
                .collect(Collectors.groupingBy(UserRoleDto::userId));
    }

    @Override
    @Transactional(readOnly = true)
    public UserRoleDto getRole(UUID userId, UUID roleId) {
        return mapper.toUserRoleDto(findAssignment(userId, roleId));
    }

    @Override
    public void validateInitialRoles(List<CreateUserRoleRequestDto> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new BadRequestException("At least one role is required");
        }
        var uniqueRoles = new HashSet<CreateUserRoleRequestDto>();
        for (CreateUserRoleRequestDto role : roles) {
            if (!uniqueRoles.add(role)) {
                throw new BadRequestException("Duplicate role assignment");
            }
        }
        roles.forEach(this::validateRole);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UserRoleDto grantRole(UUID userId, CreateUserRoleRequestDto request, UUID actorUserId) {
        validateRole(request);
        UUID competitionId = request.competitionId();
        if (competitionId != null) {
            competitionService.requireExistingCompetition(competitionId);
        }
        if (repository.existsByUser_IdAndRoleAndCompetition_Id(userId, request.role(), competitionId)) {
            throw new ConflictException("Role is already assigned in this context");
        }

        User user = entityManager.getReference(User.class, userId);
        User actor = actorUserId == null ? null : entityManager.getReference(User.class, actorUserId);
        Competition competition = competitionId == null ? null : entityManager.getReference(Competition.class, competitionId);
        UserRole assignment = new UserRole(user, request.role(), competition, actor);
        try {
            assignment = repository.saveAndFlush(assignment);
        } catch (DataIntegrityViolationException exception) {
            switch (DatabaseConstraints.violatedConstraint(exception)) {
                case "uk_user_roles_global", "uk_user_roles_context" ->
                        throw new ConflictException("Role is already assigned in this context", exception);
                default -> throw exception;
            }
        }
        auditLogService.recordRoleChange(actorUserId, userId, UserAuditAction.ROLE_GRANTED,
                request.role(), competitionId);
        return mapper.toUserRoleDto(assignment);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeRole(UserRoleDto assignment, UUID actorUserId) {
        UserRole role = findAssignment(assignment.userId(), assignment.id());
        repository.delete(role);
        auditLogService.recordRoleChange(actorUserId, role.getUser().getId(), UserAuditAction.ROLE_REVOKED,
                role.getRole(), role.getCompetition() == null ? null : role.getCompetition().getId());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockAdminChanges() {
        repository.lockAdminChanges();
    }

    private UserRole findAssignment(UUID userId, UUID roleId) {
        return repository.findByIdAndUser_Id(roleId, userId)
                .orElseThrow(() -> new NotFoundException("Role assignment not found"));
    }

    private void validateRole(CreateUserRoleRequestDto request) {
        if (request == null || request.role() == null) {
            throw new BadRequestException("Role is required");
        }
    }
}
