package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.CreateUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, uses = UserRoleMapper.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface UserMapper {

    UserDto toUserDto(User user, List<UserRoleDto> roles);

    @Mapping(source = "user.displayName", target = "name")
    @Mapping(target = "passwordChangeRequired", constant = "false")
    GetMeResponseDto toGetMeResponseDto(User user, List<UserRoleDto> roles);

    @Mapping(source = "user.displayName", target = "name")
    @Mapping(target = "enabled", expression = "java(!user.isBlocked() && !user.isDeleted())")
    GetUserResponseDto toGetUserResponseDto(User user, List<UserRoleDto> roles);

    @Mapping(target = "enabled", expression = "java(!user.isBlocked() && !user.isDeleted())")
    DeleteUserResponseDto toDeleteUserResponseDto(User user);

    CreateUserResponseDto toCreateUserResponseDto(GetUserResponseDto user, String temporaryPassword);

    @Mapping(source = "passwordChangeRequired", target = "passwordChangeRequired")
    GetMeResponseDto withPasswordChangeRequired(GetMeResponseDto profile, boolean passwordChangeRequired);
}
