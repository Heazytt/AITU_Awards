package com.github.yakupovdev.aituawards.model.dto.user.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record ResetPasswordRequestDto(
        @Schema(description = "Optional reason stored in the audit log")
        String reason
) {
}
