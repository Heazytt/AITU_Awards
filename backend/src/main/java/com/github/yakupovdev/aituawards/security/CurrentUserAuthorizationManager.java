package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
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

    public AuthorizationManager<RequestAuthorizationContext> activeUser() {
        return authorize(userService::isActiveUserWithRoles);
    }

    public AuthorizationManager<RequestAuthorizationContext> activeAdmin() {
        return authorize(userService::isActiveGlobalAdmin);
    }

    private AuthorizationManager<RequestAuthorizationContext> authorize(Predicate<UUID> hasAccess) {
        return (authentication, context) -> {
            Authentication current = authentication.get();
            return new AuthorizationDecision(current != null && current.isAuthenticated()
                    && current.getPrincipal() instanceof UserPrincipal principal
                    && principal.getUserId() != null
                    && hasAccess.test(principal.getUserId()));
        };
    }
}
