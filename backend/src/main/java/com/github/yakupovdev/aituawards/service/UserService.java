package com.github.yakupovdev.aituawards.service;

import com.github.yakupovdev.aituawards.model.dto.PaginationResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.enums.Role;

import java.util.Optional;
import java.util.UUID;

public interface UserService {

    Optional<Role> findActiveRole(UUID userId);

    UserDto getOrCreateMicrosoftUser(UUID tenantId, UUID objectId,
                                     String displayName, String email);

    GetMeResponseDto getMe(UUID currentUserId);

    PaginationResponseDto<GetUserResponseDto> getUsers(GetUsersRequestDto request);

    GetUserResponseDto getUserById(UUID id);

    GetUserResponseDto createUser(CreateUserRequestDto request);

    GetUserResponseDto updateUser(UUID id, UpdateUserRequestDto request);

    DeleteUserResponseDto deleteUser(UUID id);
}
