package com.github.yakupovdev.aituawards.security.oidc;

import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.web.util.WebUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public class MicrosoftAuthorizationRequests implements OAuth2AuthorizationRequestResolver,
        AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private static final String LINK_BASE = "/oauth2/link";
    public static final String LINK_INTENT = MicrosoftAuthorizationRequests.class.getName() + ".LINK_INTENT";

    private final DefaultOAuth2AuthorizationRequestResolver signIn;
    private final DefaultOAuth2AuthorizationRequestResolver link;
    private final HttpSessionOAuth2AuthorizationRequestRepository repository =
            new HttpSessionOAuth2AuthorizationRequestRepository();

    public MicrosoftAuthorizationRequests(ClientRegistrationRepository clients) {
        signIn = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
        link = new DefaultOAuth2AuthorizationRequestResolver(clients, LINK_BASE);
    }

    public static String beginLink(HttpServletRequest request, PasswordUserPrincipal principal) {
        HttpSession session = request.getSession(false);
        UUID ticket = UUID.randomUUID();
        var intent = new MicrosoftLinkIntent(ticket, session.getId(), principal.getUserId(),
                principal.getCredentialVersion(), Instant.now().plus(Duration.ofMinutes(5)));
        synchronized (WebUtils.getSessionMutex(session)) {
            session.setAttribute(LINK_INTENT, intent);
        }
        return request.getContextPath() + LINK_BASE + "/microsoft?ticket=" + ticket;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        OAuth2AuthorizationRequest linkRequest = link.resolve(request);
        if (linkRequest == null) {
            return signIn.resolve(request);
        }

        HttpSession session = request.getSession(false);
        if (session == null) {
            throw invalidLink();
        }
        synchronized (WebUtils.getSessionMutex(session)) {
            if (!(session.getAttribute(LINK_INTENT) instanceof MicrosoftLinkIntent intent)
                    || !intent.ticket().toString().equals(request.getParameter("ticket"))) {
                throw invalidLink();
            }
            session.removeAttribute(LINK_INTENT);
            if (!intent.matches(SecurityContextHolder.getContext().getAuthentication(), session.getId())) {
                throw invalidLink();
            }

            // The standard repository stores this intent with the authorization request under its state.
            return OAuth2AuthorizationRequest.from(linkRequest)
                    .attributes(attributes -> attributes.put(LINK_INTENT, intent))
                    .additionalParameters(parameters -> parameters.put("prompt", "select_account"))
                    .build();
        }
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        return signIn.resolve(request, registrationId);
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return repository.loadAuthorizationRequest(request);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest, HttpServletRequest request,
                                         HttpServletResponse response) {
        HttpSession session = request.getSession(authorizationRequest != null);
        if (session != null) {
            synchronized (WebUtils.getSessionMutex(session)) {
                repository.saveAuthorizationRequest(authorizationRequest, request, response);
            }
        }
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                                                                HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        synchronized (WebUtils.getSessionMutex(session)) {
            return repository.removeAuthorizationRequest(request, response);
        }
    }

    public static OAuth2AuthenticationException invalidLink() {
        return new OAuth2AuthenticationException("invalid_microsoft_link");
    }
}
