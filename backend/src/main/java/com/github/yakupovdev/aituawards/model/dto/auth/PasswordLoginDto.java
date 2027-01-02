package com.github.yakupovdev.aituawards.model.dto.auth;

import java.util.UUID;

public record PasswordLoginDto(UUID userId, String email, String passwordHash, long credentialVersion,
                               boolean passwordChangeRequired, boolean credentialsNonExpired) {

    @Override
    public String toString() {
        return "PasswordLoginDto[userId=" + userId + "]";
    }
}
