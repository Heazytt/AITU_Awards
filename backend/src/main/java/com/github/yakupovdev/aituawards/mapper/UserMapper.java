package com.github.yakupovdev.aituawards.mapper;

import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.DeleteUserResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetMeResponseDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.GetUserResponseDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface UserMapper {

    UserDto toUserDto(User user);

    @Mapping(source = "displayName", target = "name")
    GetMeResponseDto toGetMeResponseDto(User user);

    @Mapping(source = "displayName", target = "name")
    @Mapping(target = "enabled", expression = "java(!user.isBlocked() && !user.isDeleted())")
    GetUserResponseDto toGetUserResponseDto(User user);

    @Mapping(target = "enabled", expression = "java(!user.isBlocked() && !user.isDeleted())")
    DeleteUserResponseDto toDeleteUserResponseDto(User user);
}
