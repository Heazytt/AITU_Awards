package com.github.yakupovdev.aituawards.model.dto.auth.response;

public record MicrosoftLinkResponseDto(String authorizationUrl) {

    @Override
    public String toString() {
        return "MicrosoftLinkResponseDto";
    }
}
