package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration;
import com.github.yakupovdev.aituawards.exception.ConflictException;
import com.github.yakupovdev.aituawards.exception.ForbiddenException;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.CreateUserRoleRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.GetUsersRequestDto;
import com.github.yakupovdev.aituawards.model.dto.user.request.UpdateUserRequestDto;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.processor.UserRoleProcessor;
import com.github.yakupovdev.aituawards.security.principal.UserPrincipal;
import com.github.yakupovdev.aituawards.service.UserService;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestMicrosoftClientConfiguration.class)
class UserRolesPostgresIT {

    private static final String SCHEMA = "roles_it_" + UUID.randomUUID().toString().replace("-", "");
    private static final CreateUserRoleRequestDto EXPERT = new CreateUserRoleRequestDto(Role.EXPERT, null);
    private static final UUID ACTOR = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserService users;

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

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> scopedUrl(SCHEMA));
        registry.add("spring.datasource.username", UserRolesPostgresIT::username);
        registry.add("spring.datasource.password", UserRolesPostgresIT::password);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @BeforeEach
    void resetFixtures() {
        jdbc.execute("truncate table user_roles, user_audit_logs, users");
    }

    @AfterAll
    static void removeTestSchemas() {
        if (System.getenv("AITU_AWARDS_TEST_DB_URL") != null) {
            JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(databaseUrl(), username(), password()));
            db.execute("drop schema if exists " + SCHEMA + " cascade");
        }
    }

    @Test
    void createsTheCurrentSchemaWithOnlyTheInitialMigration() {
        var appliedScripts = Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getVersion() != null)
                .map(migration -> migration.getScript())
                .toList();

        assertEquals(List.of("V1__create_users.sql"), appliedScripts);
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from information_schema.columns
                where table_schema = ? and table_name = 'users' and column_name = 'role'
                """, Integer.class, SCHEMA));
    }

    @Test
    void schemaAllowsSameRoleInDifferentCompetitionsAndRejectsDuplicatesInEachScope() {
        UUID user = create("User", Role.EXPERT);
        UUID firstCompetition = UUID.randomUUID();
        UUID secondCompetition = UUID.randomUUID();

        insertRole(user, Role.EXPERT, firstCompetition);
        insertRole(user, Role.EXPERT, secondCompetition);

        assertThrows(DataIntegrityViolationException.class, () -> insertRole(user, Role.EXPERT, null));
        assertThrows(DataIntegrityViolationException.class, () -> insertRole(user, Role.EXPERT, firstCompetition));
        assertEquals(3, roles.getRoles(user).size());
    }

    @Test
    void hardDeletesAssignmentAndRegrantHasNewUuidAndIndependentAudit() {
        UUID user = create("User", Role.PARTICIPANT);
        var first = roles.grantRole(user, EXPERT, ACTOR);

        roles.revokeRole(user, first.id(), ACTOR);
        assertEquals(0, jdbc.queryForObject("select count(*) from user_roles where id = ?", Integer.class, first.id()));
        var second = roles.grantRole(user, EXPERT, ACTOR);

        assertNotEquals(first.id(), second.id());
        assertEquals(7, second.id().version());
        assertEquals(ACTOR, jdbc.queryForObject("select created_by from user_roles where id = ?", UUID.class, second.id()));
        assertEquals(List.of("ROLE_GRANTED", "ROLE_REVOKED", "ROLE_GRANTED"), jdbc.queryForList("""
                select action from user_audit_logs
                where actor_user_id = ? and target_user_id = ? and coalesce(previous_role, new_role) = 'EXPERT'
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
        users.deleteUser(blocked);
        roles.revokeRole(roleless, roles.getRoles(roleless).getFirst().id(), ACTOR);
        insertRole(first, Role.EXPERT, UUID.randomUUID());
        insertRole(first, Role.EXPERT, UUID.randomUUID());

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
    void competitionAdminCanReadOwnProfileButHasNoGlobalAdministratorRights() throws Exception {
        UUID user = create("Scoped", Role.PARTICIPANT);
        roles.revokeRole(user, roles.getRoles(user).getFirst().id(), ACTOR);
        assertFalse(users.isActiveUserWithRoles(user));
        assertThrows(ForbiddenException.class, () -> users.getMe(user));
        var session = session(user, Role.PARTICIPANT);
        mvc.perform(get("/api/me").contextPath("/api").session(session)).andExpect(status().isForbidden());

        insertRole(user, Role.ADMIN, UUID.randomUUID());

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

        roles.revokeRole(firstLogin.id(), participant.id(), ACTOR);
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
        mvc.perform(post("/api/users/{id}/roles", expert).contextPath("/api").session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"role":"ADMIN"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("ADMIN"));
        mvc.perform(get("/api/users/{id}/roles", expert).contextPath("/api").session(expertSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        UUID assignedAdminRole = roles.getRoles(expert).stream().filter(role -> role.role() == Role.ADMIN)
                .findFirst().orElseThrow().id();
        mvc.perform(delete("/api/users/{id}/roles/{roleId}", expert, assignedAdminRole)
                        .contextPath("/api").session(adminSession))
                .andExpect(status().isNoContent());

        insertRole(expert, Role.ADMIN, UUID.randomUUID());
        mvc.perform(get("/api/users/{id}/roles", expert).contextPath("/api").session(expertSession))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/me").contextPath("/api").session(expertSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles.length()").value(2));
        mvc.perform(delete("/api/users/{id}", expert).contextPath("/api").session(adminSession))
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
                () -> roles.revokeRole(first, firstRole, ACTOR),
                () -> roles.revokeRole(second, secondRole, ACTOR));

        assertNotEquals(users.isActiveGlobalAdmin(first), users.isActiveGlobalAdmin(second));
    }

    @Test
    void parallelBlockAndRevocationPreserveOneActiveGlobalAdmin() throws Exception {
        UUID first = create("First", Role.ADMIN);
        UUID second = create("Second", Role.ADMIN);
        UUID secondRole = roles.getRoles(second).getFirst().id();

        assertOneChangeConflicts(
                () -> users.updateUser(first, new UpdateUserRequestDto("First", false)),
                () -> roles.revokeRole(second, secondRole, ACTOR));

        assertNotEquals(users.isActiveGlobalAdmin(first), users.isActiveGlobalAdmin(second));
        assertEquals(1, roles.getRoles(first).size());
    }

    @Test
    void rollsBackCreatedUserRolesAndAuditWhenOneRoleAuditFails() {
        jdbc.execute("""
                alter table user_audit_logs add constraint it_reject_expert_audit check (new_role <> 'EXPERT')
                """);
        try {
            var request = new CreateUserRequestDto("rollback@aitu.kz", "Rollback",
                    List.of(new CreateUserRoleRequestDto(Role.PARTICIPANT, null), EXPERT));
            assertThrows(DataIntegrityViolationException.class, () -> users.createUser(request, ACTOR));

            assertEquals(0, jdbc.queryForObject("select count(*) from users", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from user_roles", Integer.class));
            assertEquals(0, jdbc.queryForObject("select count(*) from user_audit_logs", Integer.class));
        } finally {
            jdbc.execute("alter table user_audit_logs drop constraint it_reject_expert_audit");
        }
    }

    @Test
    void validatesJpaSchemaAndRunsCallbacksForBothBaseClasses() {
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
                """, Integer.class, SCHEMA));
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

    private static String scopedUrl(String schema) {
        String url = databaseUrl();
        return url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
    }

    private static String databaseUrl() {
        return Objects.requireNonNull(System.getenv("AITU_AWARDS_TEST_DB_URL"),
                "Set AITU_AWARDS_TEST_DB_URL to a dedicated PostgreSQL test database");
    }

    private static String username() {
        return Objects.requireNonNull(System.getenv("AITU_AWARDS_TEST_DB_USER"), "Set AITU_AWARDS_TEST_DB_USER");
    }

    private static String password() {
        return Objects.requireNonNullElse(System.getenv("AITU_AWARDS_TEST_DB_PASSWORD"), "");
    }
}
