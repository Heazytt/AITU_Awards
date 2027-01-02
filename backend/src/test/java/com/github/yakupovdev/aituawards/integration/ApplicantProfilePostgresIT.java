package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.model.dto.applicantprofile.request.UpdateApplicantProfileRequestDto;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import com.github.yakupovdev.aituawards.model.enums.Role;
import com.github.yakupovdev.aituawards.security.principal.AppPrincipal;
import com.github.yakupovdev.aituawards.security.principal.PasswordUserPrincipal;
import com.github.yakupovdev.aituawards.service.ApplicantProfileService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ApplicantProfilePostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("applicant_profile");
    private static final String ACCOUNT_NAME = "Account Display Name";
    private static final UUID COMPETITION_ID = UUID.fromString("6cb2fe03-6ecb-4a9e-9a8d-adcb436ba781");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ApplicantProfileService profiles;

    @Autowired
    private TransactionTemplate transactions;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        SCHEMA.register(registry);
    }

    @AfterAll
    static void removeTestSchema() {
        SCHEMA.drop();
    }

    @Test
    void readsInitialProfileAndEmptyPutWithoutWritingRowsOrAudit() throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        var session = session(owner);
        var initial = profile(session);
        assertEquals(ACCOUNT_NAME, initial.path("fullName").asString());
        assertEquals(email(owner), initial.path("corporateEmail").asString());
        for (String collection : List.of("education", "taughtDisciplines", "awards")) {
            assertTrue(initial.path(collection).isArray() && initial.path(collection).isEmpty());
        }
        for (String field : List.of("birthDate", "phone", "department", "positionCode", "positionAppointedAt",
                "employmentType", "aituTenureStartedAt", "academicDegree", "academicTitle", "updatedAt")) {
            assertTrue(initial.path(field).isNull(), field);
        }
        assertEquals(initial, save(session, "{}"));
        assertEquals(0, profileCount(owner));
        assertTrue(auditEntries(owner).isEmpty());
    }

    @Test
    void supportsPartialUpdatesClearingTypedCollectionsAndStableTimestamps() throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        var session = session(owner);
        var created = save(session, """
                {"phone":"+77010000000","positionCode":"TEACHER","employmentType":"FULL_TIME",
                 "birthDate":"1990-03-24","positionAppointedAt":"2023-09-01","aituTenureStartedAt":"2019-09-01",
                 "education":[{"institution":"AITU","specialty":"Computer Science","year":2018}],
                 "taughtDisciplines":["Databases"],"awards":[{"title":"Teaching Award","year":2022}]}
                """);
        assertEquals(ACCOUNT_NAME, created.path("fullName").asString());
        assertEquals(email(owner), created.path("corporateEmail").asString());
        assertEquals("1990-03-24", created.path("birthDate").asString());
        assertEquals("TEACHER", created.path("positionCode").asString());
        assertEquals("FULL_TIME", created.path("employmentType").asString());
        assertEquals("Computer Science", created.at("/education/0/specialty").asString());
        assertEquals(2018, created.at("/education/0/year").asInt());
        assertEquals("Teaching Award", created.at("/awards/0/title").asString());
        assertEquals(created, profile(session));
        assertEquals(storedTime(owner, "created_at"), time(created));
        assertEquals(json.readTree("[{\"institution\":\"AITU\",\"specialty\":\"Computer Science\",\"year\":2018}]"),
                json.readTree(jdbc.queryForObject("select education::text from applicant_profiles where user_id = ?",
                        String.class, owner)));

        var updated = save(session, """
                {"department":"School of Cybersecurity"}
                """);
        assertEquals("School of Cybersecurity", updated.path("department").asString());
        for (String untouched : created.propertyNames()) {
            if (!Set.of("department", "updatedAt").contains(untouched)) {
                assertEquals(created.path(untouched), updated.path(untouched), untouched);
            }
        }
        assertTrue(time(updated).isAfter(time(created)));
        assertEquals(storedTime(owner, "updated_at"), time(updated));
        assertEquals(updated, save(session, "{\"department\":\"School of Cybersecurity\"}"));
        assertEquals(updated, save(session, "{}"));
        assertEquals(2, auditEntries(owner).size());

        var cleared = save(session, """
                {"fullName":null,"corporateEmail":null,"phone":null,"positionCode":null,"employmentType":null,
                 "education":null,"taughtDisciplines":[],"awards":[]}
                """);
        for (String field : List.of("fullName", "corporateEmail", "phone", "positionCode", "employmentType")) {
            assertTrue(cleared.path(field).isNull(), field);
        }
        for (String collection : List.of("education", "taughtDisciplines", "awards")) {
            assertEquals(json.readTree("[]"), cleared.path(collection), collection);
        }
        assertEquals(cleared, profile(session));
        assertEquals(3, auditEntries(owner).size());
    }

    @Test
    void keepsExplicitNullOnFirstSaveAndAllowsOptionalNestedProperties() throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        var saved = save(session(owner), """
                {"fullName":null,"education":[{}],"awards":[{"year":null}],"positionAppointedAt":"%s"}
                """.formatted(LocalDate.now()));

        assertTrue(saved.path("fullName").isNull());
        assertEquals(email(owner), saved.path("corporateEmail").asString());
        assertTrue(saved.at("/education/0/institution").isNull());
        assertTrue(saved.at("/awards/0/year").isNull());
        assertEquals(1, profileCount(owner));
    }

    @Test
    void readsLegacyJsonObjectsThroughTheTypedProfileWithoutRewritingThem() throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        jdbc.update("""
                insert into applicant_profiles (id, created_at, user_id, education, awards)
                values (gen_random_uuid(), now(), ?, '[{"institution":"AITU","other":"legacy"}]', '[]')
                """, owner);

        var current = profile(session(owner));
        assertEquals("AITU", current.at("/education/0/institution").asString());
        assertTrue(current.at("/education/0/other").isMissingNode());
        assertTrue(current.path("fullName").isNull());
        assertTrue(current.path("corporateEmail").isNull());
        assertEquals(current, save(session(owner), """
                {"education":[{"institution":"AITU"}],"awards":null}
                """));
        assertEquals("legacy", jdbc.queryForObject("""
                select education -> 0 ->> 'other' from applicant_profiles where user_id = ?
                """, String.class, owner));
        assertTrue(auditEntries(owner).isEmpty());
    }

    @Test
    void auditsOnlyActualChangesAndKeepsTheAccountAndSubmittedSnapshotSeparate() throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        UUID application = submittedApplicationWithSnapshot(owner);
        var originalSnapshot = jdbc.queryForMap("select * from application_profile_snapshots where application_id = ?",
                application);
        var session = session(owner);

        save(session, """
                {"fullName":"First Profile Name","birthDate":"1990-03-24","phone":"+77010000000",
                 "corporateEmail":"first@astanait.edu.kz","positionCode":"TEACHER","department":"Engineering"}
                """);
        save(session, """
                {"fullName":"New Profile Name","birthDate":"1991-03-24","phone":"+77020000000",
                 "corporateEmail":"new@astanait.edu.kz","positionCode":"SENIOR_LECTURER","department":"Engineering"}
                """);
        profile(session);

        var events = auditEntries(owner);
        assertEquals(List.of("APPLICANT_PROFILE_CREATED", "APPLICANT_PROFILE_UPDATED"),
                events.stream().map(AuditEntry::action).toList());
        UUID profileId = jdbc.queryForObject("select id from applicant_profiles where user_id = ?", UUID.class, owner);
        for (var event : events) {
            assertEquals(profileId, event.entityId());
            assertEquals(owner, event.actorId());
            assertNull(event.competitionId());
        }
        assertNull(events.getFirst().oldValue());
        assertEquals(json.readTree("""
                {"positionCode":"TEACHER","department":"Engineering",
                 "changedFields":["positionCode","fullName","birthDate","phone","corporateEmail","department"]}
                """), events.getFirst().newValue());
        assertEquals(json.readTree("{\"positionCode\":\"TEACHER\"}"), events.getLast().oldValue());
        assertEquals(json.readTree("""
                {"positionCode":"SENIOR_LECTURER",
                 "changedFields":["positionCode","fullName","birthDate","phone","corporateEmail"]}
                """), events.getLast().newValue());
        assertEquals(ACCOUNT_NAME, jdbc.queryForObject("select display_name from users where id = ?", String.class, owner));
        assertEquals(email(owner), jdbc.queryForObject("select email from users where id = ?", String.class, owner));
        assertEquals(List.of("PARTICIPANT"), jdbc.queryForList("select role from user_roles where user_id = ?",
                String.class, owner));
        assertEquals(originalSnapshot,
                jdbc.queryForMap("select * from application_profile_snapshots where application_id = ?", application));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBodies")
    void returnsFieldErrorsAndNeverWritesAnInvalidProfile(String field, String body) throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        update(session(owner), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors['" + field + "']").isString());
        assertEquals(0, profileCount(owner));
        assertTrue(auditEntries(owner).isEmpty());
    }

    private static Stream<Arguments> invalidBodies() {
        var today = LocalDate.now();
        var tomorrow = today.plusDays(1);
        return Stream.of(
                Arguments.of("phone", "{\"phone\":\"87010000000\"}"),
                Arguments.of("corporateEmail", "{\"corporateEmail\":\"not-an-email\"}"),
                Arguments.of("birthDate", "{\"birthDate\":\"" + today + "\"}"),
                Arguments.of("birthDate", "{\"birthDate\":\"" + tomorrow + "\"}"),
                Arguments.of("positionAppointedAt", "{\"positionAppointedAt\":\"" + tomorrow + "\"}"),
                Arguments.of("aituTenureStartedAt", "{\"aituTenureStartedAt\":\"" + tomorrow + "\"}"),
                Arguments.of("birthDate", "{\"birthDate\":[1990,3,24]}"),
                Arguments.of("fullName", "{\"fullName\":\"" + "X".repeat(256) + "\"}"),
                Arguments.of("employmentType", "{\"employmentType\":\"CASUAL\"}"),
                Arguments.of("employmentType", "{\"employmentType\":0}"),
                Arguments.of("education", "{\"education\":{}}"),
                Arguments.of("education[0]", "{\"education\":[\"AITU\"]}"),
                Arguments.of("education[0].year", "{\"education\":[{\"year\":\"2020\"}]}"),
                Arguments.of("awards[0]", "{\"awards\":[null]}"),
                Arguments.of("taughtDisciplines[0]", "{\"taughtDisciplines\":[123]}"),
                Arguments.of("body", "[]"),
                Arguments.of("userId", "{\"userId\":\"" + UUID.randomUUID() + "\"}"),
                Arguments.of("updatedAt", "{\"updatedAt\":null}")
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"UNKNOWN_POSITION", "YOUNG_FACULTY", "RETIRED_POSITION"})
    void rejectsPositionCodesOutsideTheActivePositionDictionary(String code) throws Exception {
        if ("RETIRED_POSITION".equals(code)) {
            dictionary("RETIRED_POSITION", true, 1);
        }
        UUID owner = user(Role.EXPERT);
        update(session(owner), json.writeValueAsString(Map.of("positionCode", code)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.positionCode").value("Position does not exist"));
        assertEquals(0, profileCount(owner));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void allowsEachActiveRoleToSaveItsOwnProfileOnlyWithCsrf(Role role) throws Exception {
        UUID owner = user(role);
        var session = session(owner);
        mvc.perform(put("/api/me/profile").contextPath("/api").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"department\":\"Engineering\"}"))
                .andExpect(status().isForbidden());
        assertEquals(0, profileCount(owner));
        assertEquals("Engineering", save(session, "{\"department\":\"Engineering\"}").path("department").asString());
    }

    @Test
    void usesExistingGlobalAdminRulesAndReturns404OnlyForMissingOrDeletedUsers() throws Exception {
        UUID target = user(Role.PARTICIPANT);
        var admin = session(user(Role.ADMIN));
        UUID scopedAdmin = user(null);
        grantRole(scopedAdmin, Role.ADMIN, COMPETITION_ID);

        mvc.perform(get("/api/users/{id}/profile", target).contextPath("/api").session(session(user(Role.PARTICIPANT))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/users/{id}/profile", target).contextPath("/api").session(session(scopedAdmin)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/users/{id}/profile", target).contextPath("/api").session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value(ACCOUNT_NAME))
                .andExpect(jsonPath("$.corporateEmail").value(email(target)));
        assertEquals(0, profileCount(target));
        save(session(target), "{\"fullName\":\"Saved Name\"}");
        jdbc.update("update users set blocked = true where id = ?", target);
        mvc.perform(get("/api/users/{id}/profile", target).contextPath("/api").session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Saved Name"));
        assertEquals(1, auditEntries(target).size());
        jdbc.update("update users set deleted = true, deleted_at = now() where id = ?", target);
        for (UUID inaccessible : List.of(target, UUID.randomUUID())) {
            mvc.perform(get("/api/users/{id}/profile", inaccessible).contextPath("/api").session(admin))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("User not found"));
        }
    }

    @Test
    void deniesAnonymousBlockedDeletedAndRolelessUsers() throws Exception {
        mvc.perform(get("/api/me/profile").contextPath("/api")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dictionaries").contextPath("/api").param("type", "POSITION"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/me/profile").contextPath("/api").contentType(MediaType.APPLICATION_JSON).content("{}").with(csrf()))
                .andExpect(status().isUnauthorized());

        UUID blocked = user(Role.PARTICIPANT);
        UUID deleted = user(Role.PARTICIPANT);
        jdbc.update("update users set blocked = true where id = ?", blocked);
        jdbc.update("update users set deleted = true, deleted_at = now() where id = ?", deleted);
        for (UUID denied : List.of(blocked, deleted, user(null))) {
            var session = session(denied);
            mvc.perform(get("/api/me/profile").contextPath("/api").session(session)).andExpect(status().isForbidden());
            update(session, "{\"department\":\"Engineering\"}").andExpect(status().isForbidden());
            mvc.perform(get("/api/dictionaries").contextPath("/api").session(session).param("type", "POSITION"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void continuesToHonorTemporaryPasswordAndCredentialVersionRestrictions() throws Exception {
        UUID user = user(Role.EXPERT);
        jdbc.update("""
                insert into user_credentials (id, user_id, password_hash, must_change_password, password_changed_at,
                                              credential_version, created_at)
                values (gen_random_uuid(), ?, 'unused', false, now(), 1, now())
                """, user);
        var active = session(new PasswordUserPrincipal(user, email(user), "unused", 1, false, true, List.of()));
        var temporary = session(new PasswordUserPrincipal(user, email(user), "unused", 1, true, true, List.of()));

        mvc.perform(get("/api/me/profile").contextPath("/api").session(active)).andExpect(status().isOk());
        mvc.perform(get("/api/me").contextPath("/api").session(temporary)).andExpect(status().isOk());
        mvc.perform(get("/api/me/profile").contextPath("/api").session(temporary)).andExpect(status().isForbidden());
        update(temporary, "{}").andExpect(status().isForbidden());
        jdbc.update("update user_credentials set credential_version = 2 where user_id = ?", user);
        mvc.perform(get("/api/me/profile").contextPath("/api").session(active)).andExpect(status().isForbidden());
        mvc.perform(get("/api/dictionaries").contextPath("/api").param("type", "POSITION").session(active))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsDictionariesByTypeWithLocalizedTitlesAndDeterministicOrder() throws Exception {
        UUID first = dictionary("A_POSITION", false, -1);
        dictionary("B_POSITION", false, -1);
        dictionary("HIDDEN_POSITION", true, -2);
        var session = session(user(Role.EXPERT));
        try {
            mvc.perform(get("/api/dictionaries").contextPath("/api").session(session).param("type", "POSITION"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].code", contains("A_POSITION", "B_POSITION", "TEACHER", "SENIOR_LECTURER",
                            "ASSISTANT_PROFESSOR", "ASSOCIATE_PROFESSOR", "PROFESSOR")))
                    .andExpect(jsonPath("$[0].id").value(first.toString()))
                    .andExpect(jsonPath("$[0].type").value("POSITION"))
                    .andExpect(jsonPath("$[0].title.en").value("Custom position"))
                    .andExpect(jsonPath("$[0].sortOrder").value(-1));
            mvc.perform(get("/api/dictionaries").contextPath("/api").session(session).param("type", "NOMINATION"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].code", contains("YOUNG_FACULTY", "EXCELLENCE_TEACHING",
                            "DISTINGUISHED_PROFESSOR", "STUDENT_CHOICE")));
        } finally {
            jdbc.update("delete from dictionaries where code in ('A_POSITION', 'B_POSITION', 'HIDDEN_POSITION')");
        }
    }

    @Test
    void returnsAnEmptyDictionaryAndRejectsMissingOrUnknownTypes() throws Exception {
        var session = session(user(Role.PARTICIPANT));
        jdbc.update("update dictionaries set deleted = true where type = 'NOMINATION'");
        try {
            mvc.perform(get("/api/dictionaries").contextPath("/api").session(session).param("type", "NOMINATION"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        } finally {
            jdbc.update("update dictionaries set deleted = false where type = 'NOMINATION'");
        }
        mvc.perform(get("/api/dictionaries").contextPath("/api").session(session))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        mvc.perform(get("/api/dictionaries").contextPath("/api").session(session).param("type", "UNKNOWN"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rollsBackProfileWritesWhenTheDatabaseRejectsTheAuditEvent(boolean existing) throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        var session = session(owner);
        if (existing) {
            save(session, "{\"department\":\"Original department\"}");
        }
        var before = profile(session);
        jdbc.execute("""
                alter table audit_logs add constraint test_profile_audit_failure
                check (entity_type <> 'APPLICANT_PROFILE') not valid
                """);
        try {
            update(session, "{\"department\":\"Updated department\"}").andExpect(status().isInternalServerError());
            assertEquals(before, profile(session));
            assertEquals(existing ? 1 : 0, profileCount(owner));
            assertEquals(existing ? 1 : 0, auditEntries(owner).size());
        } finally {
            jdbc.execute("alter table audit_logs drop constraint test_profile_audit_failure");
        }
    }

    @Test
    void serializesConcurrentFirstWritesAndPreservesBothPartialUpdates() throws Exception {
        UUID owner = user(Role.PARTICIPANT);
        var session = session(owner);
        var firstRequest = json.readValue("{\"department\":\"Engineering\"}", UpdateApplicantProfileRequestDto.class);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var competing = transactions.execute(status -> {
                int blocker = jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                profiles.updateProfile(owner, firstRequest, Set.of("department"));
                var second = executor.submit(() -> save(session, "{\"academicDegree\":\"PhD\"}"));
                awaitBlockedTransaction(blocker);
                return second;
            });
            var saved = competing.get(10, TimeUnit.SECONDS);
            assertEquals("Engineering", saved.path("department").asString());
            assertEquals("PhD", saved.path("academicDegree").asString());
            assertEquals(saved, profile(session));
        }
        assertEquals(1, profileCount(owner));
        assertEquals(List.of("APPLICANT_PROFILE_CREATED", "APPLICANT_PROFILE_UPDATED"),
                auditEntries(owner).stream().map(AuditEntry::action).toList());
    }

    @Test
    void publishesTypedSwaggerRequestAndResponseSchemas() throws Exception {
        var specification = body(mvc.perform(get("/api/v3/api-docs").contextPath("/api")).andExpect(status().isOk()));
        assertEquals("#/components/schemas/UpdateApplicantProfileRequestDto",
                specification.at("/paths/~1me~1profile/put/requestBody/content/application~1json/schema/$ref").asString());
        assertEquals("#/components/schemas/EducationDto", specification.at(
                "/components/schemas/UpdateApplicantProfileRequestDto/properties/education/items/$ref").asString());
        assertEquals("#/components/schemas/AwardDto", specification.at(
                "/components/schemas/GetApplicantProfileResponseDto/properties/awards/items/$ref").asString());
        assertEquals("date", specification.at(
                "/components/schemas/UpdateApplicantProfileRequestDto/properties/birthDate/format").asString());
        assertEquals(json.valueToTree(List.of("FULL_TIME", "PART_TIME")), specification.at(
                "/components/schemas/UpdateApplicantProfileRequestDto/properties/employmentType/enum"));
    }

    private void awaitBlockedTransaction(int blocker) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        do {
            if (Boolean.TRUE.equals(jdbc.queryForObject("""
                    select exists (select 1 from pg_stat_activity where ? = any(pg_blocking_pids(pid)))
                    """, Boolean.class, blocker))) {
                return;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        } while (System.nanoTime() < deadline);
        fail("The second profile transaction did not wait for the first transaction");
    }

    private UUID user(Role role) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into users (id, created_at, display_name, email) values (?, now(), ?, ?)",
                id, ACCOUNT_NAME, email(id));
        if (role != null) {
            grantRole(id, role, null);
        }
        return id;
    }

    private void grantRole(UUID user, Role role, UUID competition) {
        jdbc.update("""
                insert into user_roles (id, user_id, role, competition_id, created_at)
                values (gen_random_uuid(), ?, ?, ?, now())
                """, user, role.name(), competition);
    }

    private UUID dictionary(String code, boolean deleted, int sortOrder) {
        return jdbc.queryForObject("""
                insert into dictionaries (id, created_at, type, code, title, sort_order, deleted)
                values (gen_random_uuid(), now(), ?, ?, '{"en":"Custom position"}', ?, ?)
                returning id
                """, UUID.class, DictionaryType.POSITION.name(), code, sortOrder, deleted);
    }

    private UUID submittedApplicationWithSnapshot(UUID owner) {
        UUID app = jdbc.queryForObject("""
                insert into applications (id, created_at, applicant_id, competition_id, nomination_id, rule_set_id,
                                          status, submitted_at)
                select gen_random_uuid(), now(), ?, n.competition_id, n.id, r.id, 'SUBMITTED', now()
                from nominations n join rule_sets r on n.competition_id = r.competition_id
                where n.competition_id = ? and n.requires_application order by n.id limit 1
                returning id
                """, UUID.class, owner, COMPETITION_ID);
        jdbc.update("""
                insert into application_profile_snapshots (id, created_at, application_id, data, captured_at)
                values (gen_random_uuid(), now(), ?, '{"fullName":"Submitted Name","position":{"code":"TEACHER"}}', now())
                """, app);
        return app;
    }

    private int profileCount(UUID owner) {
        return jdbc.queryForObject("select count(*) from applicant_profiles where user_id = ?", Integer.class, owner);
    }

    private List<AuditEntry> auditEntries(UUID owner) {
        return jdbc.query("""
                select action, entity_id, actor_user_id, competition_id, old_value::text, new_value::text
                from audit_logs where actor_user_id = ? and entity_type = 'APPLICANT_PROFILE'
                order by occurred_at, id
                """, (row, index) -> new AuditEntry(row.getString("action"), row.getObject("entity_id", UUID.class),
                row.getObject("actor_user_id", UUID.class), row.getObject("competition_id", UUID.class),
                row.getString("old_value") == null ? null : json.readTree(row.getString("old_value")),
                json.readTree(row.getString("new_value"))), owner);
    }

    private Instant storedTime(UUID owner, String column) {
        return jdbc.queryForObject("select " + column + " from applicant_profiles where user_id = ?",
                (row, index) -> row.getTimestamp(1).toInstant(), owner);
    }

    private static Instant time(JsonNode profile) {
        return Instant.parse(profile.path("updatedAt").asString());
    }

    private static String email(UUID user) {
        return user + "@example.com";
    }

    private static MockHttpSession session(UUID id) {
        return session(() -> id);
    }

    private static MockHttpSession session(AppPrincipal principal) {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of());
        var session = new MockHttpSession();
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(authentication));
        return session;
    }

    private JsonNode profile(MockHttpSession session) throws Exception {
        return body(mvc.perform(get("/api/me/profile").contextPath("/api").session(session)).andExpect(status().isOk()));
    }

    private JsonNode save(MockHttpSession session, String request) throws Exception {
        return body(update(session, request).andExpect(status().isOk()));
    }

    private ResultActions update(MockHttpSession session, String request) throws Exception {
        return mvc.perform(put("/api/me/profile").contextPath("/api").session(session)
                .contentType(MediaType.APPLICATION_JSON).content(request).with(csrf()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private record AuditEntry(String action, UUID entityId, UUID actorId, UUID competitionId, JsonNode oldValue,
                              JsonNode newValue) {
    }
}
