package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserRoleResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.UserRoleSummaryDto;
import com.github.yakupovdev.aituawards.model.entity.UserRole;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface UserRoleMapper {

    @Mapping(source = "user.id", target = "userId")
    @Mapping(source = "competition.id", target = "competitionId")
    UserRoleDto toUserRoleDto(UserRole assignment);

    GetUserRoleResponseDto toGetUserRoleResponseDto(UserRoleDto assignment);

    UserRoleSummaryDto toUserRoleSummaryDto(UserRoleDto assignment);
}
