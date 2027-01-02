package com.github.yakupovdev.aituawards.security.oidc;

import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import org.springframework.security.core.Authentication;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

public record MicrosoftLinkIntent(UUID ticket, String sessionId, UUID userId, long credentialVersion,
                                  Instant expiresAt) implements Serializable {

    public boolean matches(Authentication authentication, String currentSessionId) {
        return expiresAt.isAfter(Instant.now()) && sessionId.equals(currentSessionId)
                && authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof PasswordUserPrincipal password
                && userId.equals(password.getUserId()) && credentialVersion == password.getCredentialVersion()
                && !password.isPasswordChangeRequired();
    }
}
