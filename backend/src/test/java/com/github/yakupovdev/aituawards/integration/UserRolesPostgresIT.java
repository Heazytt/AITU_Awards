package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.model.dto.audit.AuditEvent;
import com.github.yakupovdev.aituawards.model.dto.audit.request.GetAuditLogsRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.entity.AuditLog;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.AuditAction;
import com.github.yakupovdev.aituawards.model.enums.AuditEntityType;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.processor.UserRoleProcessor;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.AuditLogService;
import com.github.yakupovdev.aituawards.service.UserService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.hasItems;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestMicrosoftClientConfiguration.class)
class UserRolesPostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("roles");
    private static final CreateUserRoleRequestDto EXPERT = new CreateUserRoleRequestDto(Role.EXPERT, null);
    private static final UUID ACTOR = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserService users;

    @Autowired
    private AuditLogService audit;

    @Autowired
    private UserRoleProcessor roles;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Flyway flyway;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        SCHEMA.register(registry);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    }

    @BeforeEach
    void resetFixtures() {
        // The trigger is disabled only inside this isolated schema's cleanup transaction.
        transactions.executeWithoutResult(status -> {
            jdbc.execute("alter table audit_logs disable trigger audit_logs_append_only");
            jdbc.execute("""
                    truncate table application_profile_snapshots, applications, applicant_profiles,
                        criterion_nominations, criteria, criterion_blocks, rule_sets,
                        eligibility_rules, nominations, competition_stages, competitions,
                        user_credentials, user_roles, audit_logs, users
                    """);
            jdbc.execute("alter table audit_logs enable trigger audit_logs_append_only");
        });
        jdbc.update("insert into users (id, created_at, display_name, blocked) values (?, now(), 'Actor', true)", ACTOR);
    }

    @AfterAll
    static void removeTestSchemas() {
        SCHEMA.drop();
    }

    @Test
    void appliesAllFlywayMigrationsToACleanSchema() {
        var appliedScripts = Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getVersion() != null)
                .map(migration -> migration.getScript())
                .toList();

        assertEquals(List.of("V1__create_users.sql", "V2__create_dictionaries.sql",
                "V3__create_competition_config.sql", "V4__create_user_roles.sql",
                "V5__create_user_credentials.sql", "V6__create_audit_logs.sql", "V7__seed_dictionaries.sql",
                "V8__create_applications.sql"), appliedScripts);
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from information_schema.columns
                where table_schema = ? and table_name = 'users' and column_name = 'role'
                """, Integer.class, SCHEMA.name()));
    }

    @Test
    void auditAllowsInsertAndReadButRejectsEveryMutationAndRequiresATransaction() {
        var event = AuditEvent.user(AuditAction.USER_CREATED, UUID.randomUUID(), null, Map.of("name", "System user"), null);
        assertThrows(IllegalTransactionStateException.class, () -> audit.record(event));
        assertThrows(IllegalTransactionStateException.class, () -> audit.record(null, event));

        transactions.executeWithoutResult(status -> audit.record(null, event));
        assertEquals("System user", jdbc.queryForObject("""
                select new_value->>'name' from audit_logs where entity_id = ?
                """, String.class, event.entityId()));
        for (String sql : List.of("update audit_logs set reason = 'edited' where false",
                "delete from audit_logs", "truncate audit_logs")) {
            var rejected = assertThrows(DataAccessException.class, () -> jdbc.execute(sql));
            assertTrue(rejected.getMostSpecificCause().getMessage().contains("audit_logs is append-only"));
        }
        assertEquals(1, jdbc.queryForObject("select count(*) from audit_logs", Integer.class));
    }

    @Test
    void readsAuditOnlyAsGlobalAdminWithCombinedFiltersAndStablePagination() throws Exception {
        UUID admin = create("Admin", Role.ADMIN);
        var adminSession = session(admin, Role.ADMIN);
        UUID expert = create("Expert", Role.EXPERT);
        UUID participant = create("Participant", Role.PARTICIPANT);
        UUID competition = competition(false);
        UUID scoped = create("Scoped", Role.PARTICIPANT);
        insertRole(scoped, Role.ADMIN, competition);

        mvc.perform(get("/api/audit-log").contextPath("/api")).andExpect(status().isUnauthorized());
        for (var session : List.of(session(expert, Role.EXPERT), session(participant, Role.PARTICIPANT),
                session(scoped, Role.ADMIN))) {
            mvc.perform(get("/api/audit-log").contextPath("/api").session(session)).andExpect(status().isForbidden());
        }
        mvc.perform(head("/api/audit-log").contextPath("/api").session(session(expert, Role.EXPERT)))
                .andExpect(status().isForbidden());

        UUID target = UUID.randomUUID();
        UUID lower = UUID.fromString("00000000-0000-7000-8000-000000000001");
        UUID higher = UUID.fromString("00000000-0000-7000-8000-000000000002");
        String from = "2026-12-01T06:00:00Z";
        String to = "2026-12-02T06:00:00Z";
        insertAudit(lower, target, admin, competition, from, "USER_ROLE_GRANTED");
        insertAudit(higher, target, admin, competition, from, "USER_ROLE_GRANTED");
        insertAudit(UUID.randomUUID(), target, admin, competition, to, "USER_ROLE_GRANTED");
        insertAudit(UUID.randomUUID(), target, admin, competition, from, "USER_ROLE_REVOKED");
        insertAudit(UUID.randomUUID(), expert, admin, competition, from, "USER_ROLE_GRANTED");
        insertAudit(UUID.randomUUID(), target, expert, competition, from, "USER_ROLE_GRANTED");
        insertAudit(UUID.randomUUID(), target, admin, null, from, "USER_ROLE_GRANTED");

        for (int page = 0; page < 2; page++) {
            mvc.perform(get("/api/audit-log").contextPath("/api").session(adminSession)
                            .param("entityType", "USER").param("entityId", target.toString())
                            .param("actorId", admin.toString()).param("action", "USER_ROLE_GRANTED")
                            .param("competitionId", competition.toString()).param("from", from).param("to", to)
                            .param("page", Integer.toString(page)).param("size", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].id").value((page == 0 ? higher : lower).toString()))
                    .andExpect(jsonPath("$.data[0].actor.id").value(admin.toString()))
                    .andExpect(jsonPath("$.data[0].actor.name").value("Original Admin"))
                    .andExpect(jsonPath("$.pagination.page").value(page))
                    .andExpect(jsonPath("$.pagination.totalElements").value(2))
                    .andExpect(jsonPath("$.pagination.totalPages").value(2));
        }
        mvc.perform(get("/api/audit-log").contextPath("/api").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagination.page").value(0))
                .andExpect(jsonPath("$.pagination.size").value(50));
        for (var invalid : Map.of("entityType", "UNKNOWN", "entityId", "bad-uuid", "action", "UNKNOWN",
                "from", "bad-date", "page", "-1", "size", "101").entrySet()) {
            mvc.perform(get("/api/audit-log").contextPath("/api").session(adminSession)
                            .param(invalid.getKey(), invalid.getValue()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors." + invalid.getKey()).isNotEmpty());
        }
        mvc.perform(get("/api/audit-log").contextPath("/api").session(adminSession)
                        .param("from", to).param("to", from))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit-log").contextPath("/api").session(adminSession)
                        .param("page", Integer.toString(Integer.MAX_VALUE)))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v3/api-docs").contextPath("/api"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/audit-log'].get.parameters[*].name",
                        hasItems("entityType", "entityId", "actorId", "action", "competitionId", "from", "to", "page", "size")))
                .andExpect(jsonPath("$.paths['/audit-log'].get.security[0].sessionCookie").isArray());
    }

    @Test
    void pageLoadsActorAndCompetitionWithoutAdditionalQueriesPerEntry() {
        UUID target = UUID.randomUUID();
        for (int i = 0; i < 3; i++) {
            UUID actor = create("Actor" + i, Role.EXPERT);
            insertAudit(UUID.randomUUID(), target, actor, competition(false), "2026-12-01T06:00:00Z",
                    "USER_ROLE_GRANTED");
        }
        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean enabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            var page = audit.getAuditLogs(new GetAuditLogsRequestDto(AuditEntityType.USER, target, null, null,
                    null, null, null, 0, 2));
            assertEquals(3, page.pagination().totalElements());
            assertTrue(page.data().stream().allMatch(entry -> entry.actor().id() != null && entry.competitionId() != null));
            assertEquals(2, statistics.getPrepareStatementCount());
        } finally {
            statistics.clear();
            statistics.setStatisticsEnabled(enabled);
        }
    }

    @Test
    void nameAndStatusChangesShareCorrelationAndKeepTheHistoricalActorName() throws Exception {
        UUID admin = create("Admin", Role.ADMIN);
        var session = session(admin, Role.ADMIN);
        UUID target = create("Target", Role.PARTICIPANT);
        String body = """
                {"name":"Renamed","enabled":false,"reason":"  Account reviewed  "}
                """;
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put("/api/users/{id}", target).contextPath("/api").session(session).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from audit_logs where entity_id = ? and actor_user_id = ?
                """, Integer.class, target, admin));
        assertEquals(1, jdbc.queryForObject("""
                select count(distinct correlation_id) from audit_logs where entity_id = ? and actor_user_id = ?
                """, Integer.class, target, admin));

        users.updateUser(admin, new UpdateUserRequestDto("New Admin Name", true));
        mvc.perform(get("/api/audit-log").contextPath("/api").session(session).param("entityId", target.toString())
                        .param("actorId", admin.toString()).param("action", "USER_UPDATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].oldValue.name").value("Target"))
                .andExpect(jsonPath("$.data[0].newValue.name").value("Renamed"))
                .andExpect(jsonPath("$.data[0].actor.name").value("Admin"))
                .andExpect(jsonPath("$.data[0].reason").value("Account reviewed"))
                .andExpect(jsonPath("$.data[0].correlationId").isNotEmpty());

        mvc.perform(put("/api/users/{id}", target).contextPath("/api").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Renamed","enabled":true}
                                """))
                .andExpect(status().isOk());
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(delete("/api/users/{id}", target).contextPath("/api").session(session).with(csrf())
                            .param("reason", "Account closed"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/audit-log").contextPath("/api").session(session).param("entityId", target.toString())
                        .param("actorId", admin.toString()).param("action", "USER_BLOCKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].oldValue.enabled").value(true))
                .andExpect(jsonPath("$.data[0].newValue.enabled").value(false))
                .andExpect(jsonPath("$.data[0].reason").value("Account closed"))
                .andExpect(jsonPath("$.data[0].actor.name").value("New Admin Name"));
        mvc.perform(get("/api/audit-log").contextPath("/api").session(session).param("entityId", target.toString())
                        .param("actorId", admin.toString()).param("action", "USER_UNBLOCKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].oldValue.enabled").value(false))
                .andExpect(jsonPath("$.data[0].newValue.enabled").value(true))
                .andExpect(jsonPath("$.data[0].reason").isEmpty());
    }

    @Test
    void schemaAllowsSameRoleInDifferentCompetitionsAndRejectsDuplicatesInEachScope() {
        UUID user = create("User", Role.EXPERT);
        UUID firstCompetition = competition(false);
        UUID secondCompetition = competition(false);

        insertRole(user, Role.EXPERT, firstCompetition);
        insertRole(user, Role.EXPERT, secondCompetition);

        assertThrows(DataIntegrityViolationException.class, () -> insertRole(user, Role.EXPERT, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertRole(user, Role.EXPERT, firstCompetition));
        assertEquals(3, roles.getRoles(user).size());
    }

    @Test
    void createsGlobalAndScopedRolesAndRetainsScopedAuditAfterRevocation() throws Exception {
        UUID admin = create("Admin", Role.ADMIN);
        var adminSession = session(admin, Role.ADMIN);
        UUID first = competition(false);
        UUID second = competition(false);

        mvc.perform(post("/api/users").contextPath("/api").session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email":"expert@aitu.kz","name":"Expert","roles":[
                                  {"role":"PARTICIPANT","competitionId":null},
                                  {"role":"EXPERT","competitionId":"%s"}
                                ]}
                                """.formatted(first)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0].role").value("PARTICIPANT"))
                .andExpect(jsonPath("$.roles[1].competitionId").value(first.toString()));

        UUID user = jdbc.queryForObject("select id from users where email = 'expert@aitu.kz'", UUID.class);
        for (int expectedStatus : List.of(201, 409)) {
            mvc.perform(post("/api/users/{id}/roles", user).contextPath("/api").session(adminSession).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"role":"EXPERT","competitionId":"%s","reason":"Assigned as an expert"}
                                    """.formatted(second)))
                    .andExpect(status().is(expectedStatus))
                    .andExpect(expectedStatus == 201 ? jsonPath("$.competitionId").value(second.toString())
                            : jsonPath("$.message").value("Role is already assigned in this context"));
        }

        UUID assignment = roles.getRoles(user).stream()
                .filter(role -> second.equals(role.competitionId())).findFirst().orElseThrow().id();
        mvc.perform(delete("/api/users/{id}/roles/{roleId}", user, assignment)
                        .contextPath("/api").session(adminSession).with(csrf()).param("reason", "Term ended"))
                .andExpect(status().isNoContent());
        assertEquals(2, roles.getRoles(user).size());

        transactions.executeWithoutResult(status -> {
            var events = entityManager.createQuery("""
                    select entry from AuditLog entry
                    where entry.entityId = :target and entry.competition.id = :competition
                    order by entry.occurredAt, entry.id
                    """, AuditLog.class)
                    .setParameter("target", user)
                    .setParameter("competition", second)
                    .getResultList();
            assertEquals(List.of(AuditAction.USER_ROLE_GRANTED, AuditAction.USER_ROLE_REVOKED),
                    events.stream().map(AuditLog::getAction).toList());
            for (AuditLog event : events) {
                assertEquals(7, event.getId().version());
                assertNotNull(event.getOccurredAt());
                assertEquals(admin, event.getActorUser().getId());
                assertEquals("Admin", event.getActorName());
                assertEquals(user, event.getEntityId());
                assertEquals(second, event.getCompetition().getId());
            }
            assertEquals("EXPERT", events.getFirst().getNewValue().path("role").asText());
            assertEquals(second.toString(), events.getFirst().getNewValue().path("competitionId").asText());
            assertNull(events.getFirst().getOldValue());
            assertEquals("EXPERT", events.getLast().getOldValue().path("role").asText());
            assertEquals(second.toString(), events.getLast().getOldValue().path("competitionId").asText());
            assertNull(events.getLast().getNewValue());
            assertEquals("Assigned as an expert", events.getFirst().getReason());
            assertEquals("Term ended", events.getLast().getReason());
        });
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "delete from competitions where id = ?", second));
    }

    @Test
    void missingOrDeletedCompetitionReturns404AndRollsBackInitialAssignments() throws Exception {
        UUID admin = create("Admin", Role.ADMIN);
        var adminSession = session(admin, Role.ADMIN);
        int auditCount = jdbc.queryForObject("select count(*) from audit_logs", Integer.class);
        for (UUID invalid : List.of(UUID.randomUUID(), competition(true))) {
            mvc.perform(post("/api/users/{id}/roles", admin).contextPath("/api").session(adminSession).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"role":"EXPERT","competitionId":"%s"}
                                    """.formatted(invalid)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Competition not found"));
            mvc.perform(post("/api/users").contextPath("/api").session(adminSession).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"email":"invalid@aitu.kz","name":"Invalid","roles":[
                                      {"role":"PARTICIPANT"},
                                      {"role":"EXPERT","competitionId":"%s"}
                                    ]}
                                    """.formatted(invalid)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Competition not found"));
        }
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from users where email = 'invalid@aitu.kz'", Integer.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from user_roles", Integer.class));
        assertEquals(auditCount, jdbc.queryForObject("select count(*) from audit_logs", Integer.class));
    }

    @Test
    void hardDeletesAssignmentAndRegrantHasNewUuidAndIndependentAudit() {
        UUID user = create("User", Role.PARTICIPANT);
        var first = roles.grantRole(user, EXPERT, ACTOR);

        roles.revokeRole(user, first.id(), ACTOR, null);
        assertEquals(0, jdbc.queryForObject("select count(*) from user_roles where id = ?", Integer.class, first.id()));
        var second = roles.grantRole(user, EXPERT, ACTOR);

        assertNotEquals(first.id(), second.id());
        assertEquals(7, second.id().version());
        assertEquals(ACTOR, jdbc.queryForObject("select created_by from user_roles where id = ?", UUID.class, second.id()));
        assertEquals(List.of("USER_ROLE_GRANTED", "USER_ROLE_REVOKED", "USER_ROLE_GRANTED"), jdbc.queryForList("""
                select action from audit_logs
                where actor_user_id = ? and entity_id = ? and coalesce(old_value, new_value)->>'role' = 'EXPERT'
                  and competition_id is null
                order by occurred_at, id
                """, String.class, ACTOR, user));
    }

    @Test
    void filtersAndPaginatesUsersWithoutDuplicatesAndIncludesRolelessOnUnfilteredPage() {
        UUID first = create("Alpha", Role.EXPERT);
        UUID second = create("Bravo", Role.EXPERT);
        UUID roleless = create("Charlie", Role.PARTICIPANT);
        UUID blocked = create("Delta", Role.EXPERT);
        users.deleteUser(blocked, null);
        roles.revokeRole(roleless, roles.getRoles(roleless).getFirst().id(), ACTOR, null);
        insertRole(first, Role.EXPERT, competition(false));
        insertRole(first, Role.EXPERT, competition(false));

        var page0 = users.getUsers(new GetUsersRequestDto(null, Role.EXPERT, 0, 1, "name", "asc"));
        var page1 = users.getUsers(new GetUsersRequestDto(null, Role.EXPERT, 1, 1, "name", "asc"));
        var all = users.getUsers(new GetUsersRequestDto(null, null, 0, 10, "name", "asc"));

        assertEquals(2, page0.pagination().totalElements());
        assertEquals(2, page0.pagination().totalPages());
        assertEquals(first, page0.data().getFirst().id());
        assertEquals(3, page0.data().getFirst().roles().size());
        assertEquals(second, page1.data().getFirst().id());
        assertEquals(roleless, all.data().getLast().id());
        assertTrue(all.data().getLast().roles().isEmpty());
        assertEquals(1, roles.getRoles(blocked).size());
    }

    @Test
    void listsUsersAndRolesWithBoundedSqlEvenWithDistinctCompetitionScopes() {
        UUID first = create("Alpha", Role.EXPERT);
        UUID second = create("Bravo", Role.EXPERT);
        create("Charlie", Role.EXPERT);
        insertRole(first, Role.EXPERT, competition(false));
        insertRole(first, Role.EXPERT, competition(false));
        insertRole(second, Role.EXPERT, competition(false));

        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            var page = users.getUsers(new GetUsersRequestDto(null, Role.EXPERT, 0, 2, "name", "asc"));
            assertEquals(List.of(3, 2), page.data().stream().map(user -> user.roles().size()).toList());
            assertEquals(3, statistics.getPrepareStatementCount());

            statistics.clear();
            assertEquals(3, roles.getRoles(first).size());
            assertEquals(2, statistics.getPrepareStatementCount());
        } finally {
            statistics.setStatisticsEnabled(false);
            statistics.clear();
        }
    }

    @Test
    void competitionAdminCanReadOwnProfileButHasNoGlobalAdministratorRights() throws Exception {
        UUID user = create("Scoped", Role.PARTICIPANT);
        roles.revokeRole(user, roles.getRoles(user).getFirst().id(), ACTOR, null);
        assertFalse(users.isActiveUserWithRoles(user));
        assertThrows(ForbiddenException.class, () -> users.getMe(user));
        var session = session(user, Role.PARTICIPANT);
        mvc.perform(get("/api/me").contextPath("/api").session(session)).andExpect(status().isForbidden());

        roles.grantRole(user, new CreateUserRoleRequestDto(Role.ADMIN, competition(false)), ACTOR);

        assertTrue(users.isActiveUserWithRoles(user));
        assertFalse(users.isActiveGlobalAdmin(user));
        assertEquals(Role.ADMIN, users.getMe(user).roles().getFirst().role());
        mvc.perform(get("/api/me").contextPath("/api").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/users/{id}/roles", user).contextPath("/api").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void microsoftAccountCreationAndRepeatLoginUsePersistedAssignments() {
        UUID tenant = UUID.randomUUID();
        UUID object = UUID.randomUUID();
        var firstLogin = users.getOrCreateMicrosoftUser(tenant, object, "Microsoft user", "USER@AITU.KZ");
        var participant = firstLogin.roles().getFirst();

        assertEquals(List.of(Role.PARTICIPANT), firstLogin.roles().stream().map(role -> role.role()).toList());
        assertNull(jdbc.queryForObject("select created_by from user_roles where id = ?", UUID.class, participant.id()));

        roles.revokeRole(firstLogin.id(), participant.id(), ACTOR, null);
        assertThrows(ForbiddenException.class,
                () -> users.getOrCreateMicrosoftUser(tenant, object, "Microsoft user", "user@aitu.kz"));

        var expert = roles.grantRole(firstLogin.id(), EXPERT, ACTOR);
        var repeatLogin = users.getOrCreateMicrosoftUser(tenant, object, "Microsoft user", "user@aitu.kz");

        assertEquals(firstLogin.id(), repeatLogin.id());
        assertEquals(List.of(expert), repeatLogin.roles());
    }

    @Test
    void openSessionsUseCurrentDatabaseRolesAndStatus() throws Exception {
        UUID admin = create("Admin", Role.ADMIN);
        UUID expert = create("Expert", Role.EXPERT);
        var adminSession = session(admin, Role.ADMIN);
        var expertSession = session(expert, Role.EXPERT);

        mvc.perform(get("/api/users/{id}/roles", expert).contextPath("/api").session(expertSession))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/users/{id}/roles", expert).contextPath("/api").session(adminSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"role":"ADMIN"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("ADMIN"));
        mvc.perform(get("/api/users/{id}/roles", expert).contextPath("/api").session(expertSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        UUID assignedAdminRole = roles.getRoles(expert).stream().filter(role -> role.role() == Role.ADMIN)
                .findFirst().orElseThrow().id();
        mvc.perform(delete("/api/users/{id}/roles/{roleId}", expert, assignedAdminRole)
                        .contextPath("/api").session(adminSession).with(csrf()))
                .andExpect(status().isNoContent());

        insertRole(expert, Role.ADMIN, competition(false));
        mvc.perform(get("/api/users/{id}/roles", expert).contextPath("/api").session(expertSession))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me").contextPath("/api").session(expertSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles.length()").value(2));
        mvc.perform(delete("/api/users/{id}", expert).contextPath("/api").session(adminSession).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(get("/api/me").contextPath("/api").session(expertSession)).andExpect(status().isForbidden());
        assertEquals(2, roles.getRoles(expert).size());
    }

    @Test
    void parallelRevocationsPreserveOneActiveGlobalAdmin() throws Exception {
        UUID first = create("First", Role.ADMIN);
        UUID second = create("Second", Role.ADMIN);
        UUID firstRole = roles.getRoles(first).getFirst().id();
        UUID secondRole = roles.getRoles(second).getFirst().id();

        assertOneChangeConflicts(
                () -> roles.revokeRole(first, firstRole, ACTOR, null),
                () -> roles.revokeRole(second, secondRole, ACTOR, null));

        assertNotEquals(users.isActiveGlobalAdmin(first), users.isActiveGlobalAdmin(second));
    }

    @Test
    void parallelBlockAndRevocationPreserveOneActiveGlobalAdmin() throws Exception {
        UUID first = create("First", Role.ADMIN);
        UUID second = create("Second", Role.ADMIN);
        UUID secondRole = roles.getRoles(second).getFirst().id();

        assertOneChangeConflicts(
                () -> users.updateUser(first, new UpdateUserRequestDto("First", false)),
                () -> roles.revokeRole(second, secondRole, ACTOR, null));

        assertNotEquals(users.isActiveGlobalAdmin(first), users.isActiveGlobalAdmin(second));
        assertEquals(1, roles.getRoles(first).size());
    }

    @Test
    void rollsBackCreatedUserRolesAndAuditWhenOneRoleAuditFails() {
        jdbc.execute("""
                alter table audit_logs add constraint it_reject_expert_audit check (action <> 'USER_ROLE_GRANTED' or new_value->>'role' <> 'EXPERT')
                """);
        try {
            var request = new CreateUserRequestDto("rollback@aitu.kz", "Rollback",
                    List.of(new CreateUserRoleRequestDto(Role.PARTICIPANT, null), EXPERT));
            assertThrows(DataIntegrityViolationException.class, () -> users.createUser(request, ACTOR));

            assertEquals(List.of(ACTOR), jdbc.queryForList("select id from users", UUID.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from user_roles", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from audit_logs", Integer.class));
        } finally {
            jdbc.execute("alter table audit_logs drop constraint it_reject_expert_audit");
        }
    }

    @Test
    void validatesJpaSchemaAndRunsCallbacksForUserAndRole() {
        UUID user = create("User", Role.PARTICIPANT);
        UUID role = roles.getRoles(user).getFirst().id();
        Instant createdAt = users.getUserById(user).createdAt();

        assertEquals(7, user.version());
        assertNotNull(createdAt);
        assertNotNull(jdbc.queryForObject("select created_at from user_roles where id = ?", OffsetDateTime.class, role));
        assertNull(jdbc.queryForObject("select updated_at from users where id = ?", OffsetDateTime.class, user));
        users.updateUser(user, new UpdateUserRequestDto("Renamed", true));
        assertNotNull(jdbc.queryForObject("select updated_at from users where id = ?", OffsetDateTime.class, user));
        assertEquals(createdAt, users.getUserById(user).createdAt());

        transactions.executeWithoutResult(status -> entityManager.find(User.class, user).softDelete());
        assertTrue(jdbc.queryForObject("select deleted from users where id = ?", Boolean.class, user));
        assertNotNull(jdbc.queryForObject("select deleted_at from users where id = ?", OffsetDateTime.class, user));
        transactions.executeWithoutResult(status -> entityManager.find(User.class, user).restore());
        assertFalse(jdbc.queryForObject("select deleted from users where id = ?", Boolean.class, user));
        assertNull(jdbc.queryForObject("select deleted_at from users where id = ?", OffsetDateTime.class, user));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from information_schema.columns where table_schema = ?
                  and table_name = 'user_roles' and column_name in ('updated_at', 'deleted_at', 'deleted')
                """, Integer.class, SCHEMA.name()));
    }

    private void insertAudit(UUID id, UUID entityId, UUID actorId, UUID competitionId, String time, String action) {
        jdbc.update("""
                insert into audit_logs (id, entity_id, entity_type, actor_user_id, actor_name, competition_id,
                                        occurred_at, action)
                values (?, ?, 'USER', ?, 'Original Admin', ?, ?, ?)
                """, id, entityId, actorId, competitionId, OffsetDateTime.parse(time), action);
    }

    private MockHttpSession session(UUID userId, Role role) {
        var token = new OidcIdToken("test", Instant.now(), Instant.now().plusSeconds(60), Map.of("sub", "test-user"));
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
        var principal = new UserPrincipal(userId, Set.of(role), authorities, new DefaultOidcUser(authorities, token));
        var authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities);
        var session = new MockHttpSession();
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(authentication));
        return session;
    }

    private UUID create(String name, Role role) {
        return users.createUser(new CreateUserRequestDto(name.toLowerCase(java.util.Locale.ROOT) + "@aitu.kz", name,
                List.of(new CreateUserRoleRequestDto(role, null))), ACTOR).id();
    }

    private void insertRole(UUID user, Role role, UUID competition) {
        jdbc.update("""
                insert into user_roles(id, user_id, role, competition_id, created_at)
                values (gen_random_uuid(), ?, ?, ?, now())
                """, user, role.name(), competition);
    }

    private void assertOneChangeConflicts(Runnable first, Runnable second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> runChange(barrier, first));
            var secondResult = executor.submit(() -> runChange(barrier, second));
            assertNotEquals(firstResult.get(10, TimeUnit.SECONDS), secondResult.get(10, TimeUnit.SECONDS));
        }
    }

    private boolean runChange(CyclicBarrier barrier, Runnable change) throws Exception {
        barrier.await(5, TimeUnit.SECONDS);
        try {
            change.run();
            return true;
        } catch (ConflictException exception) {
            return false;
        }
    }

    private UUID competition(boolean deleted) {
        return jdbc.queryForObject("""
                insert into competitions (id, created_at, title, start_year, end_year, deleted, deleted_at)
                values (gen_random_uuid(), now(), '{"en":"Faculty Awards"}', 2026, 2027, ?,
                        case when ? then now() end)
                returning id
                """, UUID.class, deleted, deleted);
    }
}
