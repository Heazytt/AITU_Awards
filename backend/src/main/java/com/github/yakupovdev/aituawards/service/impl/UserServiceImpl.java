package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.DatabaseConstraints;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.repository.UserRepository;
import com.github.yakupovdev.aituawards.repository.specification.UserSpecifications;
import com.github.yakupovdev.aituawards.service.UserAuditLogService;
import com.github.yakupovdev.aituawards.service.UserRoleService;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserAuditLogService auditLogService;
    private final UserRoleService userRoleService;
    private final UserMapper userMapper;

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveUserWithRoles(UUID userId) {
        return userRepository.existsActiveUserWithRoles(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveGlobalAdmin(UUID userId) {
        return userRepository.existsActiveUserWithGlobalRole(userId, Role.ADMIN);
    }

    @Override
    @Transactional(readOnly = true)
    public void requireExistingUser(UUID id) {
        if (!userRepository.existsByIdAndDeletedFalse(id)) {
            throw new NotFoundException("User not found");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public void preventLastAdminRemoval(UUID id) {
        checkOtherAdminRemains(id);
    }

    @Override
    @Transactional
    public UserDto getOrCreateMicrosoftUser(UUID tenantId, UUID objectId,
                                            String displayName, String email) {
        if (tenantId == null || objectId == null) {
            throw new BadRequestException("Microsoft identity is required");
        }
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId)
                .orElseGet(() -> findOrCreateMicrosoftUser(normalizedEmail, displayName));

        if (user.isBlocked() || user.isDeleted()) {
            throw new ForbiddenException("User access is disabled");
        }
        if (user.getMicrosoftTenantId() == null && user.getMicrosoftObjectId() == null) {
            user.setMicrosoftTenantId(tenantId);
            user.setMicrosoftObjectId(objectId);
        } else if (!tenantId.equals(user.getMicrosoftTenantId())
                || !objectId.equals(user.getMicrosoftObjectId())) {
            throw new ConflictException("Email is already linked to another Microsoft account");
        }
        if (normalizedEmail != null && !normalizedEmail.equals(user.getEmail())) {
            if (userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, user.getId())) {
                throw new ConflictException("Email is already used");
            }
            user.setEmail(normalizedEmail);
        }

        if (user.getId() == null) {
            User saved = saveUser(user);
            UserRoleDto role = userRoleService.grantRole(saved.getId(),
                    new CreateUserRoleRequestDto(Role.PARTICIPANT, null), null);
            auditLogService.recordStatusChange(saved.getId(), null, true);
            return userMapper.toUserDto(saved, List.of(role));
        }
        List<UserRoleDto> roles = userRoleService.getRoles(user.getId());
        requireRoles(roles);
        return userMapper.toUserDto(saveUser(user), roles);
    }

    @Override
    @Transactional(readOnly = true)
    public GetMeResponseDto getMe(UUID currentUserId) {
        User user = getExistingUser(currentUserId);
        if (user.isBlocked()) {
            throw new ForbiddenException("User access is disabled");
        }
        List<UserRoleDto> roles = userRoleService.getRoles(currentUserId);
        requireRoles(roles);
        return userMapper.toGetMeResponseDto(user, roles);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginationResponseDto<GetUserResponseDto> getUsers(GetUsersRequestDto request) {
        int page = request.page() == null ? 0 : request.page();
        int size = request.size() == null ? 20 : request.size();
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("Invalid pagination parameters");
        }
        String sortBy = request.sortBy() == null ? "createdAt" : request.sortBy();
        String property = switch (sortBy) {
            case "name" -> "displayName";
            case "createdAt" -> "createdAt";
            default -> throw new BadRequestException("Invalid sort field");
        };
        String direction = request.direction() == null ? "desc" : request.direction();
        if (!direction.equalsIgnoreCase("asc") && !direction.equalsIgnoreCase("desc")) {
            throw new BadRequestException("Invalid sort direction");
        }

        Sort sort = Sort.by(Sort.Direction.fromString(direction), property).and(Sort.by("id"));
        Page<User> users = userRepository.findAll(
                UserSpecifications.activeUsers(request.role(), request.search()),
                PageRequest.of(page, size, sort));
        var rolesByUser = userRoleService.getRolesByUserIds(users.stream().map(User::getId).toList());
        return PaginationResponseDto.from(users,
                user -> userMapper.toGetUserResponseDto(user, rolesByUser.getOrDefault(user.getId(), List.of())));
    }

    @Override
    @Transactional(readOnly = true)
    public GetUserResponseDto getUserById(UUID id) {
        return toUserResponse(getExistingUser(id));
    }

    @Override
    @Transactional
    public GetUserResponseDto createUser(CreateUserRequestDto request, UUID actorUserId) {
        String email = normalizeEmail(request.email());
        if (email == null || !StringUtils.hasText(request.name())) {
            throw new BadRequestException("Invalid user data");
        }
        userRoleService.validateInitialRoles(request.roles());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email is already used");
        }

        User user = new User();
        user.setEmail(email);
        user.setDisplayName(request.name().trim());
        User saved = saveUser(user);
        var roles = request.roles().stream()
                .map(role -> userRoleService.grantRole(saved.getId(), role, actorUserId))
                .toList();
        auditLogService.recordStatusChange(saved.getId(), null, true);
        return userMapper.toGetUserResponseDto(saved, roles);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public GetUserResponseDto updateUser(UUID id, UpdateUserRequestDto request) {
        if (!StringUtils.hasText(request.name()) || request.enabled() == null) {
            throw new BadRequestException("Invalid user data");
        }
        userRoleService.lockAdminChanges();
        User user = getExistingUserForUpdate(id);
        boolean previousEnabled = !user.isBlocked();
        if (previousEnabled && !request.enabled()) {
            checkOtherAdminRemains(id);
        }

        user.setDisplayName(request.name().trim());
        user.setBlocked(!request.enabled());
        User saved = saveUser(user);
        if (previousEnabled != request.enabled()) {
            auditLogService.recordStatusChange(saved.getId(), previousEnabled, request.enabled());
        }
        return toUserResponse(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DeleteUserResponseDto deleteUser(UUID id) {
        userRoleService.lockAdminChanges();
        User user = getExistingUserForUpdate(id);
        if (!user.isBlocked()) {
            checkOtherAdminRemains(id);
            user.setBlocked(true);
            user = saveUser(user);
            auditLogService.recordStatusChange(user.getId(), true, false);
        }
        return userMapper.toDeleteUserResponseDto(user);
    }

    private User findOrCreateMicrosoftUser(String email, String displayName) {
        if (email != null) {
            var existing = userRepository.findByEmailForUpdate(email);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        User user = new User();
        user.setDisplayName(StringUtils.hasText(displayName) ? displayName : "Microsoft user");
        user.setEmail(email);
        return user;
    }

    private User getExistingUser(UUID id) {
        return userRepository.findById(id)
                .filter(user -> !user.isDeleted())
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private User getExistingUserForUpdate(UUID id) {
        return userRepository.findByIdForUpdate(id)
                .filter(user -> !user.isDeleted())
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private GetUserResponseDto toUserResponse(User user) {
        return userMapper.toGetUserResponseDto(user, userRoleService.getRoles(user.getId()));
    }

    private void checkOtherAdminRemains(UUID id) {
        if (userRepository.existsActiveUserWithGlobalRole(id, Role.ADMIN)
                && !userRepository.existsOtherActiveUserWithGlobalRole(id, Role.ADMIN)) {
            throw new ConflictException("Cannot deactivate or revoke ADMIN from the last active global administrator");
        }
    }

    private void requireRoles(List<UserRoleDto> roles) {
        if (roles.isEmpty()) {
            throw new ForbiddenException("User has no assigned roles");
        }
    }

    private User saveUser(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw switch (DatabaseConstraints.violatedConstraint(exception)) {
                case "uk_users_email_ci" -> new ConflictException("Email is already used", exception);
                case "uk_users_microsoft_identity" ->
                        new ConflictException("Microsoft identity is already used", exception);
                default -> exception;
            };
        }
    }

    private String normalizeEmail(String email) {
        return StringUtils.hasText(email) ? email.trim().toLowerCase(Locale.ROOT) : null;
    }
}
