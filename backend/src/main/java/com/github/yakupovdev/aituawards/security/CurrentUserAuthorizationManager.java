package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class CurrentUserAuthorizationManager {

    private final UserService userService;

    public AuthorizationManager<RequestAuthorizationContext> activeUser() {
        return (authentication, context) -> new AuthorizationDecision(currentRole(authentication).isPresent());
    }

    public AuthorizationManager<RequestAuthorizationContext> activeAdmin() {
        return (authentication, context) ->
                new AuthorizationDecision(currentRole(authentication).filter(Role.ADMIN::equals).isPresent());
    }

    private Optional<Role> currentRole(Supplier<? extends Authentication> authentication) {
        Authentication current = authentication.get();
        if (current == null || !current.isAuthenticated()
                || !(current.getPrincipal() instanceof UserPrincipal principal)) {
            return Optional.empty();
        }
        return userService.findActiveRole(principal.getUserId());
    }
}
