package com.github.yakupovdev.aituawards.security.oidc.impl;

import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomOidcUserServiceImplTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID objectId = UUID.randomUUID();

    @Mock
    private UserService userService;

    @Mock
    private OidcUserService delegate;

    @Mock
    private OidcUserRequest request;

    private CustomOidcUserServiceImpl service;

    @BeforeEach
    void prepareOidcIdentity() {
        service = new CustomOidcUserServiceImpl(userService);
        ReflectionTestUtils.setField(service, "delegate", delegate);
        var token = new OidcIdToken("test", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", "subject", "tid", tenantId.toString(), "oid", objectId.toString(),
                        "name", "Expert", "email", "expert@aitu.kz"));
        when(delegate.loadUser(request)).thenReturn(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("SCOPE_openid")), token));
    }

    @Test
    void mapsEachGlobalRoleAndPreservesOidcAuthorities() {
        UUID userId = UUID.randomUUID();
        var roles = List.of(
                new UserRoleDto(UUID.randomUUID(), userId, Role.EXPERT, null),
                new UserRoleDto(UUID.randomUUID(), userId, Role.PARTICIPANT, null),
                new UserRoleDto(UUID.randomUUID(), userId, Role.ADMIN, UUID.randomUUID()));
        when(userService.getOrCreateMicrosoftUser(tenantId, objectId, "Expert", "expert@aitu.kz"))
                .thenReturn(new UserDto(userId, "Expert", "expert@aitu.kz", roles, false));

        var principal = (UserPrincipal) service.loadUser(request);

        assertEquals(userId, principal.getUserId());
        assertEquals(Set.of(Role.EXPERT, Role.PARTICIPANT), principal.getRoles());
        assertTrue(principal.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_EXPERT")));
        assertTrue(principal.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_PARTICIPANT")));
        assertTrue(principal.getAuthorities().contains(new SimpleGrantedAuthority("SCOPE_openid")));
        assertFalse(principal.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void rolelessUserGetsAnOauthAuthenticationError() {
        when(userService.getOrCreateMicrosoftUser(tenantId, objectId, "Expert", "expert@aitu.kz"))
                .thenThrow(new ForbiddenException("User has no assigned roles"));

        var error = assertThrows(OAuth2AuthenticationException.class, () -> service.loadUser(request));

        assertEquals("access_denied", error.getError().getErrorCode());
        assertEquals("User has no assigned roles", error.getMessage());
    }
}
