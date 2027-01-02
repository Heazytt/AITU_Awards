package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import com.github.yakupovdev.aituawards.service.UserCredentialsService;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.function.Predicate;

@Component
@RequiredArgsConstructor
public class CurrentUserAuthorizationManager {

    private final UserService userService;
    private final UserCredentialsService credentials;

    public AuthorizationManager<RequestAuthorizationContext> activeUser() {
        return authorize(userService::isActiveUserWithRoles, false);
    }

    public AuthorizationManager<RequestAuthorizationContext> activeAdmin() {
        return authorize(userService::isActiveGlobalAdmin, false);
    }

    public AuthorizationManager<RequestAuthorizationContext> passwordChangeAllowed() {
        return authorize(userService::isActiveUserWithRoles, true);
    }

    private AuthorizationManager<RequestAuthorizationContext> authorize(Predicate<UUID> hasAccess,
                                                                       boolean allowTemporaryPassword) {
        return (authentication, context) -> {
            Authentication current = authentication.get();
            return new AuthorizationDecision(current != null && current.isAuthenticated()
                    && current.getPrincipal() instanceof AppPrincipal principal
                    && principal.getUserId() != null
                    && (allowTemporaryPassword || !principal.isPasswordChangeRequired())
                    && isCurrent(principal) && hasAccess.test(principal.getUserId()));
        };
    }

    private boolean isCurrent(AppPrincipal principal) {
        return !(principal instanceof PasswordUserPrincipal password)
                || credentials.isCurrent(password.getUserId(), password.getCredentialVersion());
    }
}
