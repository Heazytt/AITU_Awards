package com.github.yakupovdev.aituawards.security.oidc.impl;

import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftOAuth2Configuration;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomOidcUserServiceImplTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID objectId = UUID.randomUUID();

    @Mock
    private UserService userService;

    @Mock
    private OAuth2LoginAuthenticationToken result;

    private CustomOidcUserServiceImpl service;

    @BeforeEach
    void prepareOidcIdentity() {
        service = new CustomOidcUserServiceImpl(userService);
        var token = new OidcIdToken("test", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", "subject", "tid", tenantId.toString(), "oid", objectId.toString(),
                        "name", "Expert", "email", "expert@aitu.kz"));
        when(result.getPrincipal()).thenReturn(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("SCOPE_openid")), token));
        when(result.getClientRegistration()).thenReturn(ClientRegistration.withRegistrationId("microsoft")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientId("test").clientSecret("test")
                .authorizationUri("https://example.invalid/authorize").tokenUri("https://example.invalid/token")
                .issuerUri(MicrosoftOAuth2Configuration.issuer(tenantId))
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}").scope("openid").build());
        var exchange = mock(OAuth2AuthorizationExchange.class);
        when(exchange.getAuthorizationRequest()).thenReturn(mock(OAuth2AuthorizationRequest.class));
        when(result.getAuthorizationExchange()).thenReturn(exchange);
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

        var principal = (UserPrincipal) service.convert(result).getPrincipal();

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

        var error = assertThrows(OAuth2AuthenticationException.class, () -> service.convert(result));

        assertEquals(CustomOidcUserServiceImpl.ACCOUNT_ERROR, error.getError().getErrorCode());
        assertEquals("User has no assigned roles", error.getError().getDescription());
    }
}
