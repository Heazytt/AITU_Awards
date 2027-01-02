package com.github.yakupovdev.aituawards.security.oidc.impl;

import com.github.yakupovdev.aituawards.exception.BusinessException;
import com.github.yakupovdev.aituawards.model.dto.user.UserDto;
import com.github.yakupovdev.aituawards.model.dto.user.UserRoleDto;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.security.oidc.CustomOidcUserService;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftLinkIntent;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftOAuth2Configuration;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.github.yakupovdev.aituawards.security.oidc.MicrosoftAuthorizationRequests.LINK_INTENT;
import static com.github.yakupovdev.aituawards.security.oidc.MicrosoftAuthorizationRequests.invalidLink;

@Service
@RequiredArgsConstructor
public class CustomOidcUserServiceImpl implements CustomOidcUserService {

    private final UserService userService;

    @Override
    public OAuth2AuthenticationToken convert(OAuth2LoginAuthenticationToken result) {
        var registration = result.getClientRegistration();
        if (!"microsoft".equals(registration.getRegistrationId()) || !(result.getPrincipal() instanceof OidcUser oidcUser)) {
            throw new OAuth2AuthenticationException("invalid_microsoft_identity");
        }
        UUID tenantId = requiredUuidClaim(oidcUser, "tid");
        UUID objectId = requiredUuidClaim(oidcUser, "oid");
        if (!MicrosoftOAuth2Configuration.issuer(tenantId).equals(registration.getProviderDetails().getIssuerUri())) {
            throw new OAuth2AuthenticationException("invalid_microsoft_tenant");
        }

        MicrosoftLinkIntent intent = result.getAuthorizationExchange().getAuthorizationRequest().getAttribute(LINK_INTENT);
        UserDto user;
        try {
            if (intent == null) {
                String displayName = StringUtils.hasText(oidcUser.getFullName()) ? oidcUser.getFullName() : objectId.toString();
                user = userService.getOrCreateMicrosoftUser(tenantId, objectId, displayName, oidcUser.getEmail());
            } else {
                if (!(result.getDetails() instanceof WebAuthenticationDetails details)
                        || !intent.matches(SecurityContextHolder.getContext().getAuthentication(), details.getSessionId())) {
                    throw invalidLink();
                }
                user = userService.linkMicrosoft(intent.userId(), intent.credentialVersion(),
                        tenantId, objectId, oidcUser.getEmail());
            }
        } catch (BusinessException exception) {
            throw new OAuth2AuthenticationException(new OAuth2Error(ACCOUNT_ERROR, exception.getMessage(), null));
        }

        Set<Role> globalRoles = user.roles().stream()
                .filter(assignment -> assignment.competitionId() == null)
                .map(UserRoleDto::role)
                .collect(Collectors.toUnmodifiableSet());
        Set<GrantedAuthority> authorities = new HashSet<>(oidcUser.getAuthorities());
        globalRoles.forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name())));
        var principal = new UserPrincipal(user.id(), globalRoles, authorities, oidcUser);
        return new OAuth2AuthenticationToken(principal, authorities, registration.getRegistrationId());
    }

    private UUID requiredUuidClaim(OidcUser user, String name) {
        String value = user.getIdToken().getClaimAsString(name);
        try {
            if (value == null) {
                throw new IllegalArgumentException("Missing claim");
            }
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new OAuth2AuthenticationException("invalid_microsoft_identity");
        }
    }
}
