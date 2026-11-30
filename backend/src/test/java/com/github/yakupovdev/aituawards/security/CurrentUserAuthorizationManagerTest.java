package com.github.yakupovdev.aituawards.security;

import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentUserAuthorizationManagerTest {

    @Mock
    private UserService userService;

    @InjectMocks
    private CurrentUserAuthorizationManager manager;

    private final RequestAuthorizationContext context =
            new RequestAuthorizationContext(new MockHttpServletRequest());

    @Test
    void demotedAdminLosesAccessOnNextRequest() {
        UUID userId = UUID.randomUUID();
        Authentication authentication = authentication(userId);
        when(userService.findActiveRole(userId)).thenReturn(Optional.of(Role.EXPERT));

        assertFalse(manager.activeAdmin().authorize(() -> authentication, context).isGranted());
        assertTrue(manager.activeUser().authorize(() -> authentication, context).isGranted());
    }

    @Test
    void disabledUserCannotUseExistingSession() {
        UUID userId = UUID.randomUUID();
        Authentication authentication = authentication(userId);
        when(userService.findActiveRole(userId)).thenReturn(Optional.empty());

        assertFalse(manager.activeAdmin().authorize(() -> authentication, context).isGranted());
        assertFalse(manager.activeUser().authorize(() -> authentication, context).isGranted());
    }

    @Test
    void newlyPromotedAdminGainsAccessOnNextRequest() {
        UUID userId = UUID.randomUUID();
        Authentication authentication = authentication(userId);
        when(userService.findActiveRole(userId)).thenReturn(Optional.of(Role.ADMIN));

        assertTrue(manager.activeAdmin().authorize(() -> authentication, context).isGranted());
    }

    @Test
    void unauthenticatedRequestDoesNotReadUserFromDatabase() {
        Authentication authentication = mock(Authentication.class);

        assertFalse(manager.activeUser().authorize(() -> authentication, context).isGranted());
        verifyNoInteractions(userService);
    }

    private Authentication authentication(UUID userId) {
        UserPrincipal principal = mock(UserPrincipal.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getPrincipal()).thenReturn(principal);
        when(principal.getUserId()).thenReturn(userId);
        return authentication;
    }
}
