package com.github.yakupovdev.aituawards.model.dto.auth.response;

public record CsrfResponseDto(String headerName, String token) {

    @Override
    public String toString() {
        return "CsrfResponseDto[headerName=" + headerName + "]";
    }
}
