package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserRoleResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.UserRoleSummaryDto;
import com.github.yakupovdev.aituawards.model.entity.UserRole;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.UUID;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface UserRoleMapper {

    @Mapping(source = "actorUserId", target = "createdBy")
    UserRole toEntity(UUID userId, CreateUserRoleRequestDto request, UUID actorUserId);

    UserRoleDto toUserRoleDto(UserRole assignment);

    GetUserRoleResponseDto toGetUserRoleResponseDto(UserRoleDto assignment);

    UserRoleSummaryDto toUserRoleSummaryDto(UserRoleDto assignment);
}
