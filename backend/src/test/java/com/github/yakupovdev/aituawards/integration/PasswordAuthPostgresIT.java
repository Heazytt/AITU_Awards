package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.exception.AuthenticationFailedException;
import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import com.github.yakupovdev.aituawards.service.AuthService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.github.yakupovdev.aituawards.integration.AuthHttpTestClient.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PasswordAuthPostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("password_auth");
    private static final String NEW_PASSWORD = "  replacement password  ";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private AuthService auth;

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
    void seedAccountsCanSignInWithoutMicrosoftAndKeepOneSessionAcrossRequests() throws Exception {
        for (var account : List.of(
                List.of(ADMIN_EMAIL, ADMIN_PASSWORD, "ADMIN"),
                List.of(EXPERT_EMAIL, EXPERT_PASSWORD, "EXPERT"),
                List.of(PARTICIPANT_EMAIL, PARTICIPANT_PASSWORD, "PARTICIPANT"))) {
            var csrf = browser.csrf(null);
            String oldSessionId = csrf.session().getId();
            var login = browser.login(csrf, "  " + account.get(0).toUpperCase(java.util.Locale.ROOT) + "  ",
                            account.get(1), "192.0.2.15")
                    .andExpect(status().isOk()).andExpect(jsonPath("$.passwordChangeRequired").value(false)).andReturn();
            var session = (MockHttpSession) login.getRequest().getSession(false);
            assertNotEquals(oldSessionId, session.getId());
            var context = (SecurityContext) session.getAttribute(SPRING_SECURITY_CONTEXT_KEY);
            assertNull(context.getAuthentication().getCredentials());
            var principal = (PasswordUserPrincipal) context.getAuthentication().getPrincipal();
            assertNull(principal.getPassword());
            browser.getJson(session, "/me").andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(account.get(0)))
                    .andExpect(jsonPath("$.roles[0].role").value(account.get(2)))
                    .andExpect(jsonPath("$.passwordHash").doesNotExist())
                    .andExpect(jsonPath("$.temporaryPassword").doesNotExist());
            mvc.perform(browser.write(csrf, "/logout", null)).andExpect(status().isForbidden());
            browser.postJson(session, "/logout", null).andExpect(status().isNoContent());
            assertTrue(session.isInvalid());
        }
        mvc.perform(get("/api/me").contextPath("/api")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/oauth2/authorization/microsoft").contextPath("/api")).andExpect(status().isUnauthorized());
    }

    @Test
    void recordsOnlySuccessfulSignInAndExplicitAuthenticatedLogout() throws Exception {
        UUID participant = userId(PARTICIPANT_EMAIL);
        var existing = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        int before = auditCount("LOGIN_SUCCESS", participant);
        expectInvalidLogin(PARTICIPANT_EMAIL, "incorrect password");
        assertEquals(before, auditCount("LOGIN_SUCCESS", participant));

        var login = browser.login(browser.csrf(existing), PARTICIPANT_EMAIL, PARTICIPANT_PASSWORD, "192.0.2.64")
                .andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        assertEquals(before + 1, auditCount("LOGIN_SUCCESS", participant));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from audit_logs where entity_id = ? and actor_user_id = ?
                  and action = 'LOGIN_SUCCESS' and entity_type = 'USER' and old_value is null
                  and new_value = '{"method":"PASSWORD"}'::jsonb and actor_name = 'Dev Participant'
                  and ip_address = '192.0.2.64' and correlation_id is not null
                """, Integer.class, participant, participant));

        int beforeLogout = auditCount("LOGOUT", participant);
        browser.postJson(session, "/logout", null).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        assertEquals(beforeLogout + 1, auditCount("LOGOUT", participant));
        assertEquals(participant, jdbc.queryForObject("""
                select actor_user_id from audit_logs where action = 'LOGOUT' and entity_id = ?
                order by occurred_at desc, id desc limit 1
                """, UUID.class, participant));
        int totalLogouts = jdbc.queryForObject("select count(*) from audit_logs where action = 'LOGOUT'", Integer.class);
        browser.postJson(null, "/logout", null).andExpect(status().isNoContent());
        assertEquals(totalLogouts, jdbc.queryForObject("select count(*) from audit_logs where action = 'LOGOUT'", Integer.class));
    }

    @Test
    void auditFailureRejectsLoginButLetsExplicitLogoutFinish() throws Exception {
        var session = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        var challenge = browser.csrf(null);
        jdbc.execute("""
                alter table audit_logs add constraint test_session_audit_failure
                check (action not in ('LOGIN_SUCCESS', 'LOGOUT')) not valid
                """);
        try {
            UUID participant = userId(PARTICIPANT_EMAIL);
            int before = auditCount("LOGIN_SUCCESS", participant);
            browser.login(challenge, PARTICIPANT_EMAIL, PARTICIPANT_PASSWORD, "192.0.2.31")
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value("Internal server error"));
            assertTrue(challenge.session().isInvalid());
            assertEquals(before, auditCount("LOGIN_SUCCESS", participant));

            UUID expert = userId(EXPERT_EMAIL);
            int beforeLogout = auditCount("LOGOUT", expert);
            browser.postJson(session, "/logout", null).andExpect(status().isNoContent());
            assertTrue(session.isInvalid());
            assertEquals(beforeLogout, auditCount("LOGOUT", expert));
        } finally {
            jdbc.execute("alter table audit_logs drop constraint test_session_audit_failure");
        }
    }

    @Test
    void globalAdminCanCreateCredentialsAndResetWhileRoleAndVersionChecksApplyToEachRequest() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        var expert = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        String email = freshEmail();
        browser.postJson(expert, "/users", createBody(email, "ADMIN", true)).andExpect(status().isForbidden());

        var created = create(admin, email, "ADMIN", true);
        UUID id = UUID.fromString(created.path("id").asText());
        String temporary = created.path("temporaryPassword").asText();
        assertTrue(encoder.matches(temporary, passwordHash(id)));
        assertNotEquals(temporary, passwordHash(id));

        var limited = browser.login(email, temporary);
        var oldLimited = browser.login(email, temporary);
        browser.getJson(limited, "/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));
        browser.getJson(limited, "/users").andExpect(status().isForbidden());
        browser.postJson(limited, "/users/" + id + "/password/reset", null).andExpect(status().isForbidden());
        browser.postJson(limited, "/auth/microsoft/link", Map.of("currentPassword", temporary))
                .andExpect(status().isForbidden());
        change(limited, "wrong", NEW_PASSWORD).andExpect(status().isUnauthorized());
        change(limited, temporary, temporary).andExpect(status().isBadRequest());
        change(limited, temporary, NEW_PASSWORD).andExpect(status().isNoContent());
        assertTrue(limited.isInvalid());
        browser.getJson(oldLimited, "/me").andExpect(status().isForbidden());
        expectInvalidLogin(email, temporary);

        var permanent = browser.login(email, NEW_PASSWORD);
        browser.getJson(permanent, "/users").andExpect(status().isOk());
        browser.postJson(expert, "/users/" + id + "/password/reset", null).andExpect(status().isForbidden());

        var reset = browser.postJson(admin, "/users/" + id + "/password/reset", Map.of("reason", "Password lost"))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store")).andReturn();
        String replacement = browser.body(reset).path("temporaryPassword").asText();
        assertNotEquals(temporary, replacement);
        assertTrue(encoder.matches(replacement, passwordHash(id)));
        browser.getJson(permanent, "/me").andExpect(status().isForbidden());
        expectInvalidLogin(email, NEW_PASSWORD);
        browser.getJson(browser.login(email, replacement), "/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordChangeRequired").value(true));

        assertEquals(List.of("USER_CREDENTIALS_CREATED", "USER_PASSWORD_CHANGED", "USER_PASSWORD_RESET"),
                jdbc.queryForList("""
                        select action from audit_logs where entity_id = ?
                        and action in ('USER_CREDENTIALS_CREATED', 'USER_PASSWORD_CHANGED', 'USER_PASSWORD_RESET')
                        order by occurred_at
                        """, String.class, id));
        assertEquals(id, jdbc.queryForObject("""
                select actor_user_id from audit_logs where entity_id = ? and action = 'USER_PASSWORD_CHANGED'
                """, UUID.class, id));
        assertEquals(userId(ADMIN_EMAIL), jdbc.queryForObject("""
                select actor_user_id from audit_logs where entity_id = ? and action = 'USER_PASSWORD_RESET'
                """, UUID.class, id));
        assertEquals(3L, version(id));
        var snapshots = jdbc.queryForList("""
                select actor_name, action, competition_id, reason, old_value::text, new_value::text
                from audit_logs where entity_id = ?
                  and action in ('USER_CREDENTIALS_CREATED', 'USER_PASSWORD_CHANGED', 'USER_PASSWORD_RESET')
                order by occurred_at, id
                """, id);
        for (int i = 0; i < snapshots.size(); i++) {
            var event = snapshots.get(i);
            assertNull(event.get("competition_id"));
            assertEquals(i == 1 ? "ADMIN Test" : "Dev Administrator", event.get("actor_name"));
            var current = assertPasswordMetadata((String) event.get("new_value"), i + 1, i != 1);
            if (i == 0) {
                assertNull(event.get("old_value"));
            } else {
                assertPasswordMetadata((String) event.get("old_value"), i, i == 1);
            }
            assertFalse(current.toString().contains(temporary));
            assertFalse(current.toString().contains(replacement));
            assertFalse(current.toString().contains(NEW_PASSWORD));
            assertFalse(current.toString().contains(passwordHash(id)));
        }
        assertEquals("Password lost", snapshots.getLast().get("reason"));
    }

    @Test
    void passwordSessionUsesLiveRolesAndOrdinaryPasswordChangeRevokesOtherSessions() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String email = freshEmail();
        var created = browser.postJson(admin, "/users", Map.of("email", email, "name", "New Admin",
                        "roles", List.of(Map.of("role", "ADMIN"), Map.of("role", "EXPERT")), "createPassword", true))
                .andExpect(status().isCreated()).andReturn();
        var user = browser.body(created);
        String id = user.path("id").asText();
        String temporary = user.path("temporaryPassword").asText();

        UUID target = UUID.fromString(id);
        var creationEvents = jdbc.queryForList("""
                select id, action, actor_user_id, actor_name, correlation_id, new_value::text
                from audit_logs where entity_id = ? order by occurred_at, id
                """, target);
        assertEquals(List.of("USER_CREATED", "USER_ROLE_GRANTED", "USER_ROLE_GRANTED", "USER_CREDENTIALS_CREATED"),
                creationEvents.stream().map(row -> row.get("action")).toList());
        assertEquals(4, creationEvents.stream().map(row -> row.get("id")).distinct().count());
        assertNotNull(creationEvents.getFirst().get("correlation_id"));
        assertEquals(1, creationEvents.stream().map(row -> row.get("correlation_id")).distinct().count());
        for (var event : creationEvents) {
            assertEquals(userId(ADMIN_EMAIL), event.get("actor_user_id"));
            assertEquals("Dev Administrator", event.get("actor_name"));
        }
        JsonNode createdSnapshot = json.readTree((String) creationEvents.getFirst().get("new_value"));
        assertEquals("New Admin", createdSnapshot.path("name").asText());
        assertEquals(email, createdSnapshot.path("email").asText());
        assertTrue(createdSnapshot.path("enabled").asBoolean());
        assertEquals(3, createdSnapshot.size());
        change(browser.login(email, temporary), temporary, NEW_PASSWORD).andExpect(status().isNoContent());
        var permanent = browser.login(email, NEW_PASSWORD);
        var secondSession = browser.login(email, NEW_PASSWORD);
        browser.getJson(permanent, "/users").andExpect(status().isOk());
        UUID adminRole = jdbc.queryForObject("""
                select id from user_roles where user_id = ? and role = 'ADMIN' and competition_id is null
                """, UUID.class, UUID.fromString(id));
        var csrf = browser.csrf(admin);
        mvc.perform(delete("/api/users/{id}/roles/{roleId}", id, adminRole).contextPath("/api").session(admin)
                        .header(csrf.header(), csrf.token()))
                .andExpect(status().isNoContent());
        browser.getJson(permanent, "/users").andExpect(status().isForbidden());
        browser.getJson(permanent, "/me").andExpect(status().isOk()).andExpect(jsonPath("$.roles.length()").value(1));

        String rotated = "ordinary password rotation";
        change(permanent, NEW_PASSWORD, rotated).andExpect(status().isNoContent());
        browser.getJson(secondSession, "/me").andExpect(status().isForbidden());
        expectInvalidLogin(email, NEW_PASSWORD);
        browser.getJson(browser.login(email, rotated), "/me").andExpect(status().isOk());
    }

    @Test
    void noCredentialsAreCreatedUnlessRequestedAndExistingUserCanReceiveThem() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String email = freshEmail();
        var created = create(admin, email, "EXPERT", false);
        UUID id = UUID.fromString(created.path("id").asText());
        assertFalse(created.has("temporaryPassword"));
        assertEquals(0, jdbc.queryForObject("select count(*) from user_credentials where user_id = ?", Integer.class, id));
        expectInvalidLogin(email, "a password that was never assigned");

        var issued = browser.postJson(admin, "/users/" + id + "/credentials", null)
                .andExpect(status().isCreated()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store")).andReturn();
        String temporary = browser.body(issued).path("temporaryPassword").asText();
        assertTrue(encoder.matches(temporary, passwordHash(id)));
        browser.postJson(admin, "/users/" + id + "/credentials", null).andExpect(status().isConflict());
        browser.getJson(browser.login(email, temporary), "/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));
    }

    @Test
    void credentialAuditFailureRollsBackUserRolesAndCredentials() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String email = freshEmail();
        var counts = accountTableCounts();
        jdbc.execute("""
                alter table audit_logs add constraint test_audit_failure
                check (action is distinct from 'USER_CREDENTIALS_CREATED') not valid
                """);
        try {
            browser.postJson(admin, "/users", createBody(email, "EXPERT", true)).andExpect(status().isInternalServerError());
            assertEquals(counts, accountTableCounts());
            assertEquals(0, jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, email));
        } finally {
            jdbc.execute("alter table audit_logs drop constraint test_audit_failure");
        }
    }

    @Test
    void inaccessibleAccountsAllGetTheSameLoginErrorAndExpiredSessionLosesAccess() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        expectInvalidLogin(freshEmail(), "incorrect password");
        expectInvalidLogin(ADMIN_EMAIL, "incorrect password");
        for (String field : List.of("blocked", "deleted", "no_roles", "expired")) {
            String email = freshEmail();
            var user = create(admin, email, "PARTICIPANT", true);
            UUID id = UUID.fromString(user.path("id").asText());
            String password = user.path("temporaryPassword").asText();
            var session = browser.login(email, password);
            switch (field) {
                case "blocked" -> jdbc.update("update users set blocked = true where id = ?", id);
                case "deleted" -> jdbc.update("update users set deleted = true where id = ?", id);
                case "no_roles" -> jdbc.update("delete from user_roles where user_id = ?", id);
                case "expired" -> jdbc.update("""
                        update user_credentials set password_changed_at = current_timestamp - interval '2 hours',
                        temporary_password_expires_at = current_timestamp - interval '1 hour' where user_id = ?
                        """, id);
                default -> throw new AssertionError(field);
            }
            browser.getJson(session, "/me").andExpect(status().isForbidden());
            expectInvalidLogin(email, password);
        }
    }

    @Test
    void rateLimitsAcrossSourcesForOneAccountAndAcrossAccountsForOneSource() throws Exception {
        var csrf = browser.csrf(null);
        String email = freshEmail();
        for (int i = 0; i < 10; i++) {
            browser.login(csrf, email, "wrong", "192.0.2." + (50 + i)).andExpect(status().isUnauthorized());
        }
        browser.login(csrf, email, "wrong", "192.0.2.61").andExpect(status().isTooManyRequests());

        for (int i = 0; i < 60; i++) {
            browser.login(csrf, freshEmail(), "wrong", "192.0.2.200").andExpect(status().isUnauthorized());
        }
        browser.login(csrf, freshEmail(), "wrong", "192.0.2.200").andExpect(status().isTooManyRequests());
    }

    @Test
    void corsPreflightAndCsrfAreEnforced() throws Exception {
        mvc.perform(options("/api/auth/login").contextPath("/api")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Content-Type, X-CSRF-TOKEN"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
        mvc.perform(options("/api/auth/login").contextPath("/api")
                        .header(HttpHeaders.ORIGIN, "https://invalid.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/login").contextPath("/api").contentType("application/json")
                        .content(json.writeValueAsString(Map.of("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        mvc.perform(post("/api/logout").contextPath("/api").session(admin)).andExpect(status().isForbidden());
        mvc.perform(post("/api/users").contextPath("/api").session(admin)).andExpect(status().isForbidden());
        browser.postJson(browser.csrf(null).session(), "/users", createBody(freshEmail(), "EXPERT", false))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void developmentSeedDoesNotOverwriteExistingUsersRolesOrPasswords() throws Exception {
        String email = freshEmail();
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        var created = create(admin, email, "EXPERT", true);
        UUID id = UUID.fromString(created.path("id").asText());
        jdbc.update("update users set email = 'expert@dev.local.saved' where email = ?", EXPERT_EMAIL);
        try {
            jdbc.update("update users set email = ?, blocked = true where id = ?", EXPERT_EMAIL, id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            String changedHash = encoder.encode(NEW_PASSWORD);
            jdbc.update("update user_credentials set password_hash = ? where user_id = ?", changedHash, id);
            String migration = new ClassPathResource("db/testdata/R__seed_test_users.sql")
                    .getContentAsString(StandardCharsets.UTF_8);
            jdbc.execute(migration);
            jdbc.execute(migration);

            assertEquals(id, userId(EXPERT_EMAIL));
            assertEquals(0, jdbc.queryForObject("select count(*) from user_roles where user_id = ?", Integer.class, id));
            assertEquals(changedHash, passwordHash(id));
            assertEquals(Boolean.TRUE, jdbc.queryForObject("select blocked from users where id = ?", Boolean.class, id));
        } finally {
            jdbc.update("update users set email = ? where id = ?", email, id);
            jdbc.update("update users set email = ? where email = 'expert@dev.local.saved'", EXPERT_EMAIL);
        }
    }

    @Test
    void concurrentResetAndChangeNeverLoseARotation() throws Exception {
        var admin = browser.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        var created = create(admin, freshEmail(), "PARTICIPANT", true);
        UUID id = UUID.fromString(created.path("id").asText());
        String temporary = created.path("temporaryPassword").asText();
        UUID actor = userId(ADMIN_EMAIL);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var change = executor.submit(() -> {
                start.await();
                try {
                    auth.changePassword(id, 1L, temporary, NEW_PASSWORD, "192.0.2.221");
                    return true;
                } catch (AuthenticationFailedException exception) {
                    return false;
                }
            });
            var reset = executor.submit(() -> {
                start.await();
                return auth.resetPassword(id, actor, null);
            });
            start.countDown();

            var result = reset.get(15, TimeUnit.SECONDS);
            boolean changed = change.get(15, TimeUnit.SECONDS);
            assertEquals(changed ? 3L : 2L, version(id));
            assertTrue(encoder.matches(result.temporaryPassword(), passwordHash(id)));
        }
    }

    private int auditCount(String action, UUID userId) {
        return jdbc.queryForObject("select count(*) from audit_logs where action = ? and entity_id = ?",
                Integer.class, action, userId);
    }

    private JsonNode assertPasswordMetadata(String snapshot, long version, boolean mustChangePassword) {
        JsonNode value = json.readTree(snapshot);
        assertEquals(3, value.size());
        assertEquals(version, value.path("credentialVersion").asLong());
        assertEquals(mustChangePassword, value.path("mustChangePassword").asBoolean());
        assertFalse(value.path("passwordChangedAt").isMissingNode());
        return value;
    }

    private ResultActions change(MockHttpSession session, String currentPassword, String newPassword) throws Exception {
        return browser.postJson(session, "/auth/password/change",
                Map.of("currentPassword", currentPassword, "newPassword", newPassword));
    }

    private void expectInvalidLogin(String email, String password) throws Exception {
        browser.login(browser.csrf(null), email, password, "192.0.2.11")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    private JsonNode create(MockHttpSession admin, String email, String role, boolean withPassword) throws Exception {
        var result = browser.postJson(admin, "/users", createBody(email, role, withPassword)).andExpect(status().isCreated());
        if (withPassword) {
            result.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        }
        return browser.body(result.andReturn());
    }

    private Map<String, Object> createBody(String email, String role, boolean withPassword) {
        return Map.of("email", email, "name", role + " Test", "roles", List.of(Map.of("role", role)),
                "createPassword", withPassword);
    }

    private String freshEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    private UUID userId(String email) {
        return jdbc.queryForObject("select id from users where email = ?", UUID.class, email);
    }

    private String passwordHash(UUID id) {
        return jdbc.queryForObject("select password_hash from user_credentials where user_id = ?", String.class, id);
    }

    private Map<String, Object> accountTableCounts() {
        return jdbc.queryForMap("""
                select (select count(*) from users) as users, (select count(*) from user_roles) as roles,
                       (select count(*) from user_credentials) as credentials,
                       (select count(*) from audit_logs) as audit
                """);
    }

    private long version(UUID id) {
        return jdbc.queryForObject("select credential_version from user_credentials where user_id = ?", Long.class, id);
    }
}
