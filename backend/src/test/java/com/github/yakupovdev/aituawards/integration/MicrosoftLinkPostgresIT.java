package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftLinkIntent;
import com.github.yakupovdev.aituawards.security.oidc.MicrosoftOAuth2Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration.TENANT;
import static com.github.yakupovdev.aituawards.integration.AuthHttpTestClient.*;
import static com.github.yakupovdev.aituawards.security.oidc.MicrosoftAuthorizationRequests.LINK_INTENT;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestMicrosoftClientConfiguration.class, MicrosoftLinkPostgresIT.MockMicrosoftTokens.class})
class MicrosoftLinkPostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("microsoft_link");
    private static final String PERMANENT = "Permanent password for Microsoft tests";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private MockMicrosoftTokens tokens;

    private AuthHttpTestClient browser;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        SCHEMA.register(registry);
    }

    @AfterAll
    static void removeTestSchema() {
        SCHEMA.drop();
    }

    @BeforeEach
    void setUp() {
        browser = new AuthHttpTestClient(mvc, json);
    }

    @Test
    void microsoftCreatesParticipantAndUsesStableIdentityOnLaterSignIn() throws Exception {
        String email = freshEmail();
        UUID objectId = UUID.randomUUID();
        MockHttpSession session = microsoftLogin(email, objectId);
        browser.getJson(session, "/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0].role").value("PARTICIPANT"));
        UUID id = userId(email);
        assertEquals(0, jdbc.queryForObject("select count(*) from user_credentials where user_id = ?", Integer.class, id));
        assertEquals(1, microsoftLoginCount(id));
        assertEquals(4, jdbc.queryForObject("select count(*) from audit_logs where entity_id = ?", Integer.class, id));
        assertEquals(1, jdbc.queryForObject("""
                select count(distinct correlation_id) from audit_logs where entity_id = ?
                """, Integer.class, id));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from audit_logs where entity_id = ? and (correlation_id is null or ip_address is null)
                """, Integer.class, id));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from audit_logs where entity_id = ? and actor_user_id is null and actor_name is null
                  and action in ('USER_CREATED', 'USER_ROLE_GRANTED')
                """, Integer.class, id));
        var repeat = microsoftLogin(freshEmail(), objectId);
        browser.getJson(repeat, "/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.email").value(email));
        browser.postJson(repeat, "/logout", null).andExpect(status().isNoContent());
        assertTrue(repeat.isInvalid());
        assertEquals(2, microsoftLoginCount(id));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from audit_logs where entity_id = ? and actor_user_id = ? and action = 'LOGOUT'
                """, Integer.class, id, id));
    }

    @Test
    void auditFailureRejectsMicrosoftSession() throws Exception {
        String email = freshEmail();
        var authorization = start(null, "/api/oauth2/authorization/microsoft");
        jdbc.execute("""
                alter table audit_logs add constraint test_microsoft_login_audit_failure
                check (action <> 'LOGIN_SUCCESS') not valid
                """);
        try {
            complete(authorization, email, UUID.randomUUID(), TENANT).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value("Internal server error"));
            assertTrue(authorization.session().isInvalid());
            assertEquals(0, microsoftLoginCount(userId(email)));
        } finally {
            jdbc.execute("alter table audit_logs drop constraint test_microsoft_login_audit_failure");
        }
    }

    @Test
    void supportsPrecreatedAccountsWithAndWithoutAnExplicitMicrosoftIdentity() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        for (boolean exactIdentity : List.of(false, true)) {
            String email = freshEmail();
            UUID objectId = UUID.randomUUID();
            String response = browser.postJson(admin, "/users", exactIdentity
                            ? Map.of("email", email, "name", "Precreated", "roles", List.of(Map.of("role", "EXPERT")),
                                    "microsoftTenantId", TENANT, "microsoftObjectId", objectId)
                            : Map.of("email", email, "name", "Precreated", "roles", List.of(Map.of("role", "EXPERT"))))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.temporaryPassword").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            String expectedId = json.readTree(response).path("id").asText();
            var session = microsoftLogin(exactIdentity ? freshEmail() : email, objectId);
            browser.getJson(session, "/me").andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(expectedId)).andExpect(jsonPath("$.email").value(email))
                    .andExpect(jsonPath("$.roles.length()").value(1)).andExpect(jsonPath("$.roles[0].role").value("EXPERT"));
            var issued = browser.postJson(admin, "/users/" + expectedId + "/credentials", null)
                    .andExpect(status().isCreated()).andReturn();
            String temporary = browser.body(issued).path("temporaryPassword").asText();
            browser.getJson(browser.login(email, temporary), "/me").andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(expectedId)).andExpect(jsonPath("$.passwordChangeRequired").value(true));
            assertEquals(objectId, linkedObject(UUID.fromString(expectedId)));
        }
    }

    @Test
    void passwordAccountRequiresExplicitLinkAndKeepsBothSignInMethodsAfterLinking() throws Exception {
        String email = freshEmail();
        var passwordSession = localAccount(email);
        UUID expectedId = userId(email);
        UUID objectId = UUID.randomUUID();

        var ordinary = start(null, "/api/oauth2/authorization/microsoft");
        complete(ordinary, email, objectId, TENANT).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Microsoft account cannot be linked through sign-in"));
        assertNull(linkedObject(expectedId));
        assertEquals(0, microsoftLoginCount(expectedId));

        var authorization = start(passwordSession, linkUrl(passwordSession, PERMANENT));
        complete(authorization, email.toUpperCase(java.util.Locale.ROOT), objectId, TENANT)
                .andExpect(status().isFound()).andExpect(redirectedUrl("/api/me"));
        browser.getJson(passwordSession, "/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(expectedId.toString()))
                .andExpect(jsonPath("$.roles.length()").value(1)).andExpect(jsonPath("$.roles[0].role").value("EXPERT"));
        assertEquals(objectId, linkedObject(expectedId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from audit_logs where actor_user_id = ? and entity_id = ?
                  and action = 'USER_MICROSOFT_LINKED' and actor_name = 'Local Expert'
                  and competition_id is null
                  and old_value = '{"microsoftLinked":false}'::jsonb
                  and new_value = '{"microsoftLinked":true}'::jsonb
                """, Integer.class, expectedId, expectedId));
        assertEquals(1, microsoftLoginCount(expectedId));

        var local = browser.login(email, PERMANENT);
        var microsoft = microsoftLogin(email, objectId);
        for (var session : List.of(local, microsoft)) {
            browser.getJson(session, "/me").andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(expectedId.toString()));
        }

        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        browser.postJson(admin, "/users/" + expectedId + "/password/reset", null).andExpect(status().isOk());
        browser.getJson(local, "/me").andExpect(status().isForbidden());
        browser.getJson(microsoft, "/me").andExpect(status().isOk());
        jdbc.update("update users set blocked = true where id = ?", expectedId);
        browser.getJson(microsoft, "/me").andExpect(status().isForbidden());
        browser.getJson(local, "/me").andExpect(status().isForbidden());
    }

    @Test
    void linkRejectsMissingMismatchedOrAlreadyUsedIdentityAndUntrustedTenant() throws Exception {
        var passwordSession = localAccount(freshEmail());
        String email = browser.body(browser.getJson(passwordSession, "/me").andReturn()).path("email").asText();
        UUID id = userId(email);

        complete(start(passwordSession, linkUrl(passwordSession, PERMANENT)), freshEmail(), UUID.randomUUID(), TENANT)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Microsoft account email does not match your account email."));
        complete(start(passwordSession, linkUrl(passwordSession, PERMANENT)), null, UUID.randomUUID(), TENANT)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Microsoft account did not provide an email address."));
        complete(start(passwordSession, linkUrl(passwordSession, PERMANENT)), email, UUID.randomUUID(), UUID.randomUUID())
                .andExpect(status().isUnauthorized());

        UUID taken = UUID.randomUUID();
        microsoftLogin(freshEmail(), taken);
        complete(start(passwordSession, linkUrl(passwordSession, PERMANENT)), email, taken, TENANT)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Microsoft identity is already used"));
        assertNull(linkedObject(id));
    }

    @Test
    void stateIsBoundToOriginalSessionAndUserAndCanOnlyBeUsedOnce() throws Exception {
        String email = freshEmail();
        var session = localAccount(email);
        UUID objectId = UUID.randomUUID();
        String url = linkUrl(session, PERMANENT);
        var authorization = start(session, url);
        mvc.perform(get(url).contextPath("/api").session(session)).andExpect(status().isUnauthorized());
        callback(new MockHttpSession(), authorization.state(), "unused").andExpect(status().isUnauthorized());
        callback(session, "wrong-state", "unused").andExpect(status().isUnauthorized());

        var other = localAccount(freshEmail());
        Object originalContext = session.getAttribute(SPRING_SECURITY_CONTEXT_KEY);
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, other.getAttribute(SPRING_SECURITY_CONTEXT_KEY));
        complete(authorization, email, objectId, TENANT).andExpect(status().isUnauthorized());
        assertNull(linkedObject(userId(email)));

        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, originalContext);
        complete(authorization, email, objectId, TENANT).andExpect(status().isUnauthorized());
        var valid = start(session, linkUrl(session, PERMANENT));
        complete(valid, email, objectId, TENANT).andExpect(status().isFound());
        complete(valid, email, objectId, TENANT).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredIntentOrRotatedCredentialsCannotFallBackToOrdinarySignIn() throws Exception {
        String email = freshEmail();
        UUID objectId = UUID.randomUUID();
        var session = localAccount(email);
        var expired = start(session, linkUrl(session, PERMANENT));
        var request = new MockHttpServletRequest();
        request.setSession(session);
        request.setParameter("state", expired.state());
        var store = new HttpSessionOAuth2AuthorizationRequestRepository();
        var original = store.loadAuthorizationRequest(request);
        MicrosoftLinkIntent valid = original.getAttribute(LINK_INTENT);
        var staleIntent = new MicrosoftLinkIntent(valid.ticket(), valid.sessionId(), valid.userId(),
                valid.credentialVersion(), Instant.now().minusSeconds(1));
        var staleRequest = OAuth2AuthorizationRequest.from(original)
                .attributes(attributes -> attributes.put(LINK_INTENT, staleIntent)).build();
        store.saveAuthorizationRequest(staleRequest, request, new MockHttpServletResponse());
        complete(expired, email, objectId, TENANT).andExpect(status().isUnauthorized());

        var rotated = start(session, linkUrl(session, PERMANENT));
        browser.postJson(browser.login(ADMIN_EMAIL, ADMIN_PASSWORD), "/users/" + userId(email) + "/password/reset", null)
                .andExpect(status().isOk());
        complete(rotated, email, objectId, TENANT).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Password session is no longer valid"));
        assertNull(linkedObject(userId(email)));
    }

    private int microsoftLoginCount(UUID userId) {
        return jdbc.queryForObject("""
                select count(*) from audit_logs where entity_id = ? and actor_user_id = ?
                  and action = 'LOGIN_SUCCESS' and actor_name is not null and old_value is null
                  and new_value = '{"method":"MICROSOFT"}'::jsonb
                """, Integer.class, userId, userId);
    }

    private MockHttpSession localAccount(String email) throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        var result = browser.postJson(admin, "/users", Map.of("email", email, "name", "Local Expert", "createPassword", true,
                "roles", List.of(Map.of("role", "EXPERT")))).andExpect(status().isCreated()).andReturn();
        String password = browser.body(result).path("temporaryPassword").asText();
        var temporarySession = browser.login(email, password);
        browser.postJson(temporarySession, "/auth/password/change", Map.of("currentPassword", password, "newPassword", PERMANENT))
                .andExpect(status().isNoContent());
        return browser.login(email, PERMANENT);
    }

    private MockHttpSession microsoftLogin(String email, UUID objectId) throws Exception {
        var authorization = start(null, "/api/oauth2/authorization/microsoft");
        var result = complete(authorization, email, objectId, TENANT).andExpect(status().isFound()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String linkUrl(MockHttpSession session, String password) throws Exception {
        var result = browser.postJson(session, "/auth/microsoft/link", Map.of("currentPassword", password))
                .andExpect(status().isOk()).andReturn();
        return browser.body(result).path("authorizationUrl").asText();
    }

    private Authorization start(MockHttpSession session, String path) throws Exception {
        var request = get(path).contextPath("/api");
        if (session != null) {
            request.session(session);
        }
        var result = mvc.perform(request).andExpect(status().isFound()).andReturn();
        var params = UriComponentsBuilder.fromUriString(result.getResponse().getRedirectedUrl()).build().getQueryParams();
        return new Authorization((MockHttpSession) result.getRequest().getSession(false),
                UriUtils.decode(params.getFirst("state"), StandardCharsets.UTF_8), params.getFirst("nonce"));
    }

    private ResultActions complete(Authorization authorization, String email, UUID objectId, UUID tenant) throws Exception {
        String code = UUID.randomUUID().toString();
        var token = Jwt.withTokenValue(code).header("alg", "RS256").subject(objectId.toString())
                .issuer(MicrosoftOAuth2Configuration.issuer(TENANT)).audience(List.of("test"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .claim("tid", tenant.toString()).claim("oid", objectId.toString()).claim("name", "Microsoft User")
                .claim("nonce", authorization.nonce());
        if (email != null) {
            token.claim("email", email);
        }
        tokens.idTokens.put(code, token.build());
        return callback(authorization.session(), authorization.state(), code);
    }

    private ResultActions callback(MockHttpSession session, String state, String code) throws Exception {
        return mvc.perform(get("/api/login/oauth2/code/microsoft").contextPath("/api").session(session)
                .param("state", state).param("code", code));
    }

    private UUID userId(String email) {
        return jdbc.queryForObject("select id from users where email = ?", UUID.class, email);
    }

    private UUID linkedObject(UUID userId) {
        return jdbc.queryForObject("select microsoft_object_id from users where id = ?", UUID.class, userId);
    }

    private String freshEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    private record Authorization(MockHttpSession session, String state, String nonce) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class MockMicrosoftTokens {

        private final Map<String, Jwt> idTokens = new ConcurrentHashMap<>();

        @Bean
        OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenClient() {
            return request -> OAuth2AccessTokenResponse.withToken("test-access-token")
                    .tokenType(OAuth2AccessToken.TokenType.BEARER).expiresIn(600).scopes(request.getClientRegistration().getScopes())
                    .additionalParameters(Map.of("id_token", request.getAuthorizationExchange().getAuthorizationResponse().getCode()))
                    .build();
        }

        @Bean
        JwtDecoderFactory<ClientRegistration> mockIdTokenDecoder() {
            return registration -> this.idTokens::remove;
        }
    }
}
