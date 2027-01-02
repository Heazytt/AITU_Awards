package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.DatabaseConstraints;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserProfileDefaultsDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.model.value.UserEmail;
import com.github.yakupovdev.aituawards.repository.UserRepository;
import com.github.yakupovdev.aituawards.repository.specification.UserSpecifications;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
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
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final UserRoleService userRoleService;
    private final UserMapper userMapper;
    private final UserCredentialsService credentials;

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
    @Transactional(readOnly = true)
    public UserProfileDefaultsDto getProfileDefaults(UUID id) {
        User user = getExistingUser(id);
        return new UserProfileDefaultsDto(user.getDisplayName(), user.getEmail());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UserProfileDefaultsDto getProfileDefaultsForUpdate(UUID id) {
        User user = getExistingUserForUpdate(id);
        requireEnabled(user);
        return new UserProfileDefaultsDto(user.getDisplayName(), user.getEmail());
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
        User user = userRepository.findByMicrosoftTenantIdAndMicrosoftObjectId(tenantId, objectId)
                .orElseGet(() -> findOrCreateMicrosoftUser(UserEmail.normalize(email), displayName));
        requireEnabled(user);
        if (user.getId() != null && tenantId.equals(user.getMicrosoftTenantId())
                && objectId.equals(user.getMicrosoftObjectId())) {
            return toActiveUserDto(user);
        }
        if (user.getMicrosoftTenantId() != null || user.getMicrosoftObjectId() != null
                || (user.getId() != null && credentials.exists(user.getId()))) {
            throw new ConflictException("Microsoft account cannot be linked through sign-in");
        }
        user.setMicrosoftTenantId(tenantId);
        user.setMicrosoftObjectId(objectId);

        if (user.getId() == null) {
            User saved = saveUser(user);
            recordUserCreated(null, saved);
            UserRoleDto role = userRoleService.grantRole(saved.getId(),
                    new CreateUserRoleRequestDto(Role.PARTICIPANT, null), null);
            recordMicrosoftLinked(saved.getId());
            return userMapper.toUserDto(saved, List.of(role));
        }
        UserDto result = toActiveUserDto(user);
        saveUser(user);
        recordMicrosoftLinked(user.getId());
        return result;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockCredentialAccount(UUID userId, boolean requireActive) {
        User user = getExistingUserForUpdate(userId);
        if (requireActive) {
            requireEnabled(user);
            requireRoles(userRoleService.getRoles(userId));
        } else if (user.isBlocked()) {
            throw new ConflictException("User access is disabled");
        }
        if (UserEmail.normalize(user.getEmail()) == null) {
            throw new ConflictException("Local credentials require an email address");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireUnlinkedMicrosoftAccount(UUID userId) {
        validateMicrosoftLinkTarget(getExistingUserForUpdate(userId));
    }

    @Override
    @Transactional
    public UserDto linkMicrosoft(UUID userId, long credentialVersion, UUID tenantId, UUID objectId, String email) {
        User user = getExistingUserForUpdate(userId);
        validateMicrosoftLinkTarget(user);
        List<UserRoleDto> roles = userRoleService.getRoles(userId);
        requireRoles(roles);
        if (!credentials.isCurrent(userId, credentialVersion)) {
            throw new ForbiddenException("Password session is no longer valid");
        }
        String normalizedEmail = UserEmail.normalize(email);
        if (normalizedEmail == null) {
            throw new BadRequestException("Microsoft account did not provide an email address.");
        }
        if (!normalizedEmail.equals(UserEmail.normalize(user.getEmail()))) {
            throw new ConflictException("Microsoft account email does not match your account email.");
        }
        user.setMicrosoftTenantId(tenantId);
        user.setMicrosoftObjectId(objectId);
        saveUser(user);
        recordMicrosoftLinked(userId);
        return userMapper.toUserDto(user, roles);
    }

    private void validateMicrosoftLinkTarget(User user) {
        requireEnabled(user);
        if (user.getMicrosoftTenantId() != null || user.getMicrosoftObjectId() != null) {
            throw new ConflictException("A Microsoft account is already linked");
        }
    }

    private void requireEnabled(User user) {
        if (user.isBlocked() || user.isDeleted()) {
            throw new ForbiddenException("User access is disabled");
        }
    }

    private UserDto toActiveUserDto(User user) {
        List<UserRoleDto> roles = userRoleService.getRoles(user.getId());
        requireRoles(roles);
        return userMapper.toUserDto(user, roles);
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
        String email = UserEmail.normalize(request.email());
        if (email == null || !StringUtils.hasText(request.name())) {
            throw new BadRequestException("Invalid user data");
        }
        if ((request.microsoftTenantId() == null) != (request.microsoftObjectId() == null)) {
            throw new BadRequestException("Microsoft tenant ID and object ID must be provided together");
        }
        userRoleService.validateInitialRoles(request.roles());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email is already used");
        }

        User user = new User();
        user.setEmail(email);
        user.setDisplayName(request.name().trim());
        user.setMicrosoftTenantId(request.microsoftTenantId());
        user.setMicrosoftObjectId(request.microsoftObjectId());
        User saved = saveUser(user);
        recordUserCreated(actorUserId, saved);
        var roles = request.roles().stream()
                .map(role -> userRoleService.grantRole(saved.getId(), role, actorUserId))
                .toList();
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

        String previousName = user.getDisplayName();
        String name = request.name().trim();
        boolean nameChanged = !Objects.equals(previousName, name);
        boolean statusChanged = previousEnabled != request.enabled();
        if (!nameChanged && !statusChanged) {
            return toUserResponse(user);
        }

        user.setDisplayName(name);
        user.setBlocked(!request.enabled());
        User saved = saveUser(user);
        if (nameChanged) {
            auditLogService.record(AuditEvent.user(AuditAction.USER_UPDATED, id,
                    Map.of("name", previousName), Map.of("name", name), request.reason()));
        }
        if (statusChanged) {
            recordStatusChange(id, previousEnabled, request.enabled(), request.reason());
        }
        return toUserResponse(saved);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DeleteUserResponseDto deleteUser(UUID id, String reason) {
        userRoleService.lockAdminChanges();
        User user = getExistingUserForUpdate(id);
        if (!user.isBlocked()) {
            checkOtherAdminRemains(id);
            user.setBlocked(true);
            user = saveUser(user);
            recordStatusChange(id, true, false, reason);
        }
        return userMapper.toDeleteUserResponseDto(user);
    }

    private void recordUserCreated(UUID actorId, User user) {
        var snapshot = new CreatedUserSnapshot(user.getDisplayName(), user.getEmail(), !user.isBlocked());
        auditLogService.record(actorId, AuditEvent.user(AuditAction.USER_CREATED, user.getId(), null, snapshot, null));
    }

    private void recordStatusChange(UUID id, boolean previousEnabled, boolean enabled, String reason) {
        AuditAction action = enabled ? AuditAction.USER_UNBLOCKED : AuditAction.USER_BLOCKED;
        auditLogService.record(AuditEvent.user(action, id,
                Map.of("enabled", previousEnabled), Map.of("enabled", enabled), reason));
    }

    private void recordMicrosoftLinked(UUID userId) {
        auditLogService.record(userId, AuditEvent.user(AuditAction.USER_MICROSOFT_LINKED, userId,
                Map.of("microsoftLinked", false), Map.of("microsoftLinked", true), null));
    }

    private record CreatedUserSnapshot(String name, String email, boolean enabled) {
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

}
