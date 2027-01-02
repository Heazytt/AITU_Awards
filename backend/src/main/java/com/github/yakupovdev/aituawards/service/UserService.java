package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserProfileDefaultsDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;

import java.util.UUID;

public interface UserService {

    boolean isActiveUserWithRoles(UUID userId);

    boolean isActiveGlobalAdmin(UUID userId);

    void requireExistingUser(UUID id);

    UserProfileDefaultsDto getProfileDefaults(UUID id);

    UserProfileDefaultsDto getProfileDefaultsForUpdate(UUID id);

    void preventLastAdminRemoval(UUID id);

    UserDto getOrCreateMicrosoftUser(UUID tenantId, UUID objectId, String displayName, String email);

    void lockCredentialAccount(UUID userId, boolean requireActive);

    void requireUnlinkedMicrosoftAccount(UUID userId);

    UserDto linkMicrosoft(UUID userId, long credentialVersion, UUID tenantId, UUID objectId, String email);

    GetMeResponseDto getMe(UUID currentUserId);

    PaginationResponseDto<GetUserResponseDto> getUsers(GetUsersRequestDto request);

    GetUserResponseDto getUserById(UUID id);

    GetUserResponseDto createUser(CreateUserRequestDto request, UUID actorUserId);

    GetUserResponseDto updateUser(UUID id, UpdateUserRequestDto request);

    DeleteUserResponseDto deleteUser(UUID id, String reason);
}
