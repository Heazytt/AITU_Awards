package com.github.yakupovdev.aituawards.service.impl;

import com.github.yakupovdev.aituawards.exception.BadRequestException;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.exception.NotFoundException;
import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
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
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserAuditLogService auditLogService;
    private final UserMapper userMapper;

    @Override
    @Transactional(readOnly = true)
    public Optional<Role> findActiveRole(UUID userId) {
        return userRepository.findActiveRoleById(userId);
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
            userRepository.findByEmailIgnoreCase(normalizedEmail)
                    .filter(other -> !other.getId().equals(user.getId()))
                    .ifPresent(other -> {
                        throw new ConflictException("Email is already used");
                    });
            user.setEmail(normalizedEmail);
        }

        boolean isNew = user.getId() == null;
        User saved = saveUser(user);
        if (isNew) {
            auditLogService.recordChange(saved.getId(), null, saved.getRole(), null, true);
        }
        return userMapper.toUserDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public GetMeResponseDto getMe(UUID currentUserId) {
        User user = getExistingUser(currentUserId);
        if (user.isBlocked()) {
            throw new ForbiddenException("User access is disabled");
        }
        return userMapper.toGetMeResponseDto(user);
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

        Sort sort = Sort.by(Sort.Direction.fromString(direction), property);
        Page<User> users = userRepository.findAll(
                UserSpecifications.activeUsers(request.role(), request.search()),
                PageRequest.of(page, size, sort));
        return PaginationResponseDto.from(users, userMapper::toGetUserResponseDto);
    }

    @Override
    @Transactional(readOnly = true)
    public GetUserResponseDto getUserById(UUID id) {
        return userMapper.toGetUserResponseDto(getExistingUser(id));
    }

    @Override
    @Transactional
    public GetUserResponseDto createUser(CreateUserRequestDto request) {
        String email = normalizeEmail(request.email());
        if (email == null || !StringUtils.hasText(request.name()) || request.role() == null) {
            throw new BadRequestException("Invalid user data");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email is already used");
        }

        User user = new User();
        user.setEmail(email);
        user.setDisplayName(request.name().trim());
        user.setRole(request.role());
        User saved = saveUser(user);
        auditLogService.recordChange(saved.getId(), null, saved.getRole(), null, true);
        return userMapper.toGetUserResponseDto(saved);
    }

    @Override
    @Transactional
    public GetUserResponseDto updateUser(UUID id, UpdateUserRequestDto request) {
        if (!StringUtils.hasText(request.name()) || request.role() == null || request.enabled() == null) {
            throw new BadRequestException("Invalid user data");
        }
        User user = getExistingUser(id);
        Role previousRole = user.getRole();
        boolean previousEnabled = !user.isBlocked();
        preventLastAdminChange(user, request.role(), request.enabled());

        user.setDisplayName(request.name().trim());
        user.setRole(request.role());
        user.setBlocked(!request.enabled());
        User saved = saveUser(user);
        if (previousRole != saved.getRole() || previousEnabled != request.enabled()) {
            auditLogService.recordChange(saved.getId(), previousRole, saved.getRole(),
                    previousEnabled, request.enabled());
        }
        return userMapper.toGetUserResponseDto(saved);
    }

    @Override
    @Transactional
    public DeleteUserResponseDto deleteUser(UUID id) {
        User user = getExistingUser(id);
        if (!user.isBlocked()) {
            preventLastAdminChange(user, user.getRole(), false);
            user.setBlocked(true);
            User saved = saveUser(user);
            auditLogService.recordChange(saved.getId(), saved.getRole(), saved.getRole(), true, false);
            user = saved;
        }
        return userMapper.toDeleteUserResponseDto(user);
    }

    private User findOrCreateMicrosoftUser(String email, String displayName) {
        if (email != null) {
            var existing = userRepository.findByEmailIgnoreCase(email);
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

    private void preventLastAdminChange(User user, Role newRole, boolean newEnabled) {
        if (user.getRole() == Role.ADMIN && !user.isBlocked()
                && (newRole != Role.ADMIN || !newEnabled)) {
            List<User> activeAdmins = userRepository.findActiveByRoleForUpdate(Role.ADMIN);
            if (activeAdmins.size() <= 1) {
                throw new ConflictException("Cannot deactivate or demote the last active administrator");
            }
        }
    }

    private User saveUser(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("Email or Microsoft identity is already used", exception);
        }
    }

    private String normalizeEmail(String email) {
        return StringUtils.hasText(email) ? email.trim().toLowerCase(Locale.ROOT) : null;
    }
}
