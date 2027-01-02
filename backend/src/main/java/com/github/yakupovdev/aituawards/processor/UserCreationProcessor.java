package com.github.yakupovdev.aituawards.processor;

import com.github.yakupovdev.aituawards.mapper.UserMapper;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.response.CreateUserResponseDto;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class UserCreationProcessor {

    private final UserService users;
    private final UserCredentialsService credentials;
    private final UserMapper mapper;

    @Transactional
    public CreateUserResponseDto createUser(CreateUserRequestDto request, UUID actorUserId) {
        var user = users.createUser(request, actorUserId);
        String temporaryPassword = Boolean.TRUE.equals(request.createPassword())
                ? credentials.create(user.id(), actorUserId).temporaryPassword() : null;
        return mapper.toCreateUserResponseDto(user, temporaryPassword);
    }
}
