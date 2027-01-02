package com.github.yakupovdev.aituawards.model.dto.auth.response;

import java.time.Instant;

public record TemporaryPasswordResponseDto(String temporaryPassword, Instant temporaryPasswordExpiresAt) {

    @Override
    public String toString() {
        return "TemporaryPasswordResponseDto[temporaryPasswordExpiresAt=" + temporaryPasswordExpiresAt + "]";
    }
}
