package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.model.enums.CompetitionStageType;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStatus;
import com.github.yakupovdev.aituawards.repository.CompetitionRepository;
import com.github.yakupovdev.aituawards.service.CompetitionService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.yakupovdev.aituawards.integration.AuthHttpTestClient.EXPERT_EMAIL;
import static com.github.yakupovdev.aituawards.integration.AuthHttpTestClient.EXPERT_PASSWORD;
import static com.github.yakupovdev.aituawards.integration.AuthHttpTestClient.PARTICIPANT_EMAIL;
import static com.github.yakupovdev.aituawards.integration.AuthHttpTestClient.PARTICIPANT_PASSWORD;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PublishedCompetitionPostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("published_competition");
    private static final UUID COMPETITION = UUID.fromString("6cb2fe03-6ecb-4a9e-9a8d-adcb436ba781");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private CompetitionService competitions;

    @Autowired
    private CompetitionRepository competitionRepository;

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
    void seedCreatesLocalizedDictionariesAndConfigurationOnlyOnce() {
        assertEquals(List.of("YOUNG_FACULTY", "EXCELLENCE_TEACHING", "DISTINGUISHED_PROFESSOR", "STUDENT_CHOICE"),
                dictionaryCodes("NOMINATION"));
        assertEquals(List.of("TEACHER", "SENIOR_LECTURER", "ASSISTANT_PROFESSOR", "ASSOCIATE_PROFESSOR", "PROFESSOR"),
                dictionaryCodes("POSITION"));
        assertEquals(9, jdbc.queryForObject("""
                select count(*) from dictionaries where jsonb_exists_all(title, array['kk', 'ru', 'en'])
                """, Integer.class));
        int criteriaCount = jdbc.queryForObject("select count(*) from criteria", Integer.class);
        assertEquals(13, criteriaCount);
        assertEquals(37, jdbc.queryForObject("select count(*) from criterion_nominations", Integer.class));
        assertEquals(6, jdbc.queryForObject("select count(*) from eligibility_rules", Integer.class));
        assertEquals(100, jdbc.queryForObject("select sum(max_score) from criterion_blocks", Integer.class));
        assertEquals(List.of(5, 5, 5, 6, 5, 9, 5), rootMaxima("I"));
        assertEquals(List.of(14, 30, 3, 3), rootMaxima("II"));
        assertEquals(List.of(5, 5), rootMaxima("III"));
        var stages = jdbc.query("""
                select stage_type, starts_at, ends_at from competition_stages
                where competition_id = ? order by starts_at
                """, (rs, row) -> new StageWindow(rs.getString("stage_type"),
                rs.getObject("starts_at", OffsetDateTime.class), rs.getObject("ends_at", OffsetDateTime.class)),
                COMPETITION);
        assertEquals(List.of("SUBMISSION", "COMPLETENESS_CHECK", "EXPERT_REVIEW", "COMMISSION", "APPEAL",
                "PUBLICATION"), stages.stream().map(StageWindow::type).toList());
        assertTrue(stages.getFirst().startsAt().toInstant().isBefore(Instant.now()));
        assertTrue(stages.getFirst().endsAt().toInstant().isAfter(Instant.now()));
        for (int index = 1; index < stages.size(); index++) {
            assertEquals(stages.get(index - 1).endsAt(), stages.get(index).startsAt());
        }

        insertCompetition(2027, "PUBLISHED", false);
        jdbc.update("update competition_stages set starts_at = starts_at - interval '1 hour' where competition_id = ?",
                COMPETITION);
        jdbc.update("update criteria set title = '{\"en\":\"Existing criterion\"}' where code = '7'");
        jdbc.update("update users set display_name = 'Existing participant' where email = ?", PARTICIPANT_EMAIL);
        List<String> tables = List.of("dictionaries", "competitions", "competition_stages", "nominations",
                "eligibility_rules", "rule_sets", "criterion_blocks", "criteria", "criterion_nominations", "users");
        var before = tables.stream().map(this::rows).toList();
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/testdata/R__seed_test_competition.sql"));
            return null;
        });
        assertEquals(before, tables.stream().map(this::rows).toList());
    }

    @Test
    void activeUsersCanReadThePublishedConfigurationWithoutAddingAuditEvents() throws Exception {
        var session = browser.login(PARTICIPANT_EMAIL, PARTICIPANT_PASSWORD);
        int auditCount = jdbc.queryForObject("select count(*) from audit_logs", Integer.class);
        browser.getJson(session, "/competitions/current")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(COMPETITION.toString()))
                .andExpect(jsonPath("$.title.kk").isString())
                .andExpect(jsonPath("$.startYear").value(2026))
                .andExpect(jsonPath("$.endYear").value(2027))
                .andExpect(jsonPath("$.stages", hasSize(6)))
                .andExpect(jsonPath("$.stages[0].type").value("SUBMISSION"))
                .andExpect(jsonPath("$.stages[0].startsAt").isString())
                .andExpect(jsonPath("$.stages[5].type").value("PUBLICATION"))
                .andExpect(jsonPath("$.stages[5].endsAt").isString());
        browser.getJson(session, "/competitions/" + COMPETITION + "/nominations")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", contains("YOUNG_FACULTY", "EXCELLENCE_TEACHING",
                        "DISTINGUISHED_PROFESSOR", "STUDENT_CHOICE")))
                .andExpect(jsonPath("$[*].passingScore", contains(30.0, 50.0, 50.0, 0.0)))
                .andExpect(jsonPath("$[*].requiresApplication", contains(true, true, true, false)))
                .andExpect(jsonPath("$[0].title.ru").isString())
                .andExpect(jsonPath("$[0].description.en").isString())
                .andExpect(jsonPath("$[0].eligibilityRules[*].ruleType",
                        contains("ALLOWED_POSITIONS", "MIN_TENURE_YEARS", "MAX_TENURE_YEARS")))
                .andExpect(jsonPath("$[0].eligibilityRules[0].params.positions", contains("TEACHER", "SENIOR_LECTURER")))
                .andExpect(jsonPath("$[0].eligibilityRules[0].description.kk").isString())
                .andExpect(jsonPath("$[1].eligibilityRules[0].params.alternatives[1].minYears").value(1))
                .andExpect(jsonPath("$[1].eligibilityRules[1].params.minScore").value(70))
                .andExpect(jsonPath("$[2].eligibilityRules[0].sortOrder").value(1))
                .andExpect(jsonPath("$[3].eligibilityRules").isEmpty());
        browser.getJson(session, criteriaPath(nominationId("YOUNG_FACULTY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.eligibleStartYear").value(2022))
                .andExpect(jsonPath("$.eligibleEndYear").value(2026))
                .andExpect(jsonPath("$.blocks[*].maxScore", contains(40.0, 50.0, 10.0)))
                .andExpect(jsonPath("$.blocks[0].criteria[*].fullCode", contains("I.3", "I.4", "I.5", "I.6", "I.7")))
                .andExpect(jsonPath("$.blocks[1].criteria[0].children").isEmpty());
        browser.getJson(session, criteriaPath(nominationId("STUDENT_CHOICE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocks").isEmpty());
        assertEquals(auditCount, jdbc.queryForObject("select count(*) from audit_logs", Integer.class));

        var expertSession = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        browser.getJson(expertSession, criteriaPath(nominationId("DISTINGUISHED_PROFESSOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocks[0].criteria[0].fullCode").value("I.1"))
                .andExpect(jsonPath("$.blocks[0].criteria[0].evidenceRequired").value(true))
                .andExpect(jsonPath("$.blocks[0].criteria[2].confirmationSource").value("SOCIOLOGIST"));
    }

    @Test
    void rejectsAnonymousBlockedAndRevokedSessionsOnAllThreeRoutes() throws Exception {
        var participant = browser.login(PARTICIPANT_EMAIL, PARTICIPANT_PASSWORD);
        var expert = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        jdbc.update("update users set blocked = true where email = ?", PARTICIPANT_EMAIL);
        jdbc.update("delete from user_roles where user_id = (select id from users where email = ?)", EXPERT_EMAIL);

        for (String path : List.of("/competitions/current", "/competitions/" + COMPETITION + "/nominations",
                criteriaPath(nominationId("YOUNG_FACULTY")))) {
            mvc.perform(get("/api" + path).contextPath("/api")).andExpect(status().isUnauthorized());
            browser.getJson(participant, path).andExpect(status().isForbidden());
            browser.getJson(expert, path).andExpect(status().isForbidden());
        }
    }

    @Test
    void documentsTheRoutesWithSessionSecurityAndTheirActualResponses() throws Exception {
        var result = mvc.perform(get("/api/v3/api-docs").contextPath("/api"))
                .andExpect(status().isOk()).andReturn();
        var paths = browser.body(result).path("paths");
        for (String path : List.of("/competitions/current", "/competitions/{id}/nominations",
                "/nominations/{id}/criteria")) {
            var operation = paths.path(path).path("get");
            assertTrue(operation.path("security").path(0).has("sessionCookie"));
            var responses = operation.path("responses");
            for (String statusCode : List.of("200", "401", "403", "404")) {
                assertTrue(responses.has(statusCode), path + " response " + statusCode);
            }
            assertTrue(responses.path("200").path("content").isObject(), path);
            assertEquals(path.contains("{id}"), responses.has("400"), path);
        }
    }

    @Test
    void prioritizesOpenSubmissionsAndFallsBackToLatestPublishedCompetition() throws Exception {
        var olderOpen = insertCompetition(2025, "PUBLISHED", false);
        var latestClosed = insertCompetition(2028, "PUBLISHED", false);
        insertCompetition(2029, "ARCHIVED", false);
        insertCompetition(2030, "DRAFT", false);
        insertCompetition(2031, "PUBLISHED", true);
        var now = OffsetDateTime.now();
        insertSubmission(olderOpen, now.minusDays(1), now.plusDays(1));

        assertEquals(COMPETITION, competitions.getCurrentCompetition().id());
        jdbc.update("update competition_stages set ends_at = starts_at + interval '1 hour'");
        assertEquals(latestClosed, competitions.getCurrentCompetition().id());

        insertSubmission(latestClosed, now.minusDays(1), now);
        jdbc.update("update competition_stages set starts_at = ?, ends_at = ? where competition_id = ?",
                now, now.plusDays(1), olderOpen);
        var matching = competitionRepository.findCurrentCandidates(CompetitionStatus.PUBLISHED,
                CompetitionStageType.SUBMISSION, now.toInstant(), PageRequest.ofSize(1));
        assertEquals(olderOpen, matching.getFirst().getId());

        jdbc.update("update competitions set status = 'ARCHIVED' where status = 'PUBLISHED'");
        var session = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        browser.getJson(session, "/competitions/current").andExpect(status().isNotFound());
    }

    @Test
    void selectsLatestPublishedVersionAndKeepsOnlyLinkedBranchesOfItsTree() throws Exception {
        var session = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        UUID young = nominationId("YOUNG_FACULTY");
        UUID professor = nominationId("DISTINGUISHED_PROFESSOR");
        var now = OffsetDateTime.now();
        var published = insertRuleSet(COMPETITION, 2, now.minusDays(1), false);
        insertRuleSet(COMPETITION, 3, null, false);
        insertRuleSet(COMPETITION, 4, now.plusDays(1), false);
        insertRuleSet(COMPETITION, 5, now.minusDays(1), true);
        insertRuleSet(insertCompetition(2027, "PUBLISHED", false), 6, now.minusDays(1), false);
        var block = insertBlock(published, "I", 40);
        var root = insertCriterion(block, null, "6", "SUM", 1);
        var group = insertCriterion(block, root, "6.1", "MAX", 1);
        var linked = insertCriterion(block, group, "6.1.2", "FIXED", 1);
        link(linked, young);
        link(insertCriterion(block, group, "6.1.1", "FIXED", 1), young);
        link(insertCriterion(block, group, "6.1.3", "FIXED", 1), professor);
        var linkedRoot = insertCriterion(block, null, "7", "SUM", 2);
        link(linkedRoot, young);
        insertCriterion(block, linkedRoot, "7.1", "FIXED", 1);
        insertCriterion(insertBlock(published, "II", 50), null, "1", "MANUAL", 1);

        browser.getJson(session, criteriaPath(young))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nominationId").value(young.toString()))
                .andExpect(jsonPath("$.ruleSetId").value(published.toString()))
                .andExpect(jsonPath("$.versionNumber").value(2))
                .andExpect(jsonPath("$.blocks", hasSize(1)))
                .andExpect(jsonPath("$.blocks[0].maxScore").value(40))
                .andExpect(jsonPath("$.blocks[0].criteria[*].fullCode", contains("I.6", "I.7")))
                .andExpect(jsonPath("$.blocks[0].criteria[*].applicable", contains(false, true)))
                .andExpect(jsonPath("$.blocks[0].criteria[1].children").isEmpty())
                .andExpect(jsonPath("$.blocks[0].criteria[0].children[0].applicable").value(false))
                .andExpect(jsonPath("$.blocks[0].criteria[0].children[0].children[*].fullCode",
                        contains("I.6.1.1", "I.6.1.2")))
                .andExpect(jsonPath("$.blocks[0].criteria[0].children[0].children[1].id").value(linked.toString()))
                .andExpect(jsonPath("$.blocks[0].criteria[0].children[0].children[1].applicable").value(true));
    }

    @Test
    void returnsBadRequestForInvalidIdsAndNotFoundForUnavailableResources() throws Exception {
        var session = browser.login(EXPERT_EMAIL, EXPERT_PASSWORD);
        browser.getJson(session, "/competitions/not-a-uuid/nominations").andExpect(status().isBadRequest());
        browser.getJson(session, "/nominations/not-a-uuid/criteria").andExpect(status().isBadRequest());
        browser.getJson(session, "/competitions/" + UUID.randomUUID() + "/nominations").andExpect(status().isNotFound());
        browser.getJson(session, criteriaPath(UUID.randomUUID())).andExpect(status().isNotFound());

        UUID young = nominationId("YOUNG_FACULTY");
        jdbc.update("update rule_sets set published_at = null where competition_id = ?", COMPETITION);
        browser.getJson(session, criteriaPath(young)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Published rule set not found"));

        jdbc.update("update nominations set deleted = true, deleted_at = now() where id = ?", young);
        browser.getJson(session, "/competitions/" + COMPETITION + "/nominations")
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)));
        browser.getJson(session, criteriaPath(young)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Published nomination not found"));

        UUID professor = nominationId("DISTINGUISHED_PROFESSOR");
        for (String unavailable : List.of("DRAFT", "ARCHIVED")) {
            jdbc.update("update competitions set status = ? where id = ?", unavailable, COMPETITION);
            competitions.requireExistingCompetition(COMPETITION);
            browser.getJson(session, "/competitions/" + COMPETITION + "/nominations").andExpect(status().isNotFound());
            browser.getJson(session, criteriaPath(professor)).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Published nomination not found"));
        }
        jdbc.update("update competitions set status = 'PUBLISHED', deleted = true, deleted_at = now() where id = ?",
                COMPETITION);
        browser.getJson(session, "/competitions/" + COMPETITION + "/nominations").andExpect(status().isNotFound());
        browser.getJson(session, criteriaPath(professor)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Published nomination not found"));
    }

    private List<String> dictionaryCodes(String type) {
        return jdbc.queryForList("select code from dictionaries where type = ? order by sort_order", String.class, type);
    }

    private List<Integer> rootMaxima(String blockCode) {
        return jdbc.queryForList("""
                select c.max_score from criteria c join criterion_blocks b on b.id = c.block_id
                where b.code = ? and c.parent_id is null order by c.sort_order
                """, Integer.class, blockCode);
    }

    private List<Map<String, Object>> rows(String table) {
        return jdbc.queryForList("select * from " + table + " order by id");
    }

    private UUID nominationId(String code) {
        return jdbc.queryForObject("""
                select n.id from nominations n join dictionaries d on d.id = n.dictionary_id
                where n.competition_id = ? and d.code = ?
                """, UUID.class, COMPETITION, code);
    }

    private String criteriaPath(UUID nominationId) {
        return "/nominations/" + nominationId + "/criteria";
    }

    private UUID insertCompetition(int year, String status, boolean deleted) {
        return jdbc.queryForObject("""
                insert into competitions (id, created_at, title, start_year, end_year, status, deleted)
                values (gen_random_uuid(), now(), '{"en":"Integration test"}', ?, ?, ?, ?) returning id
                """, UUID.class, year, year + 1, status, deleted);
    }

    private void insertSubmission(UUID competitionId, OffsetDateTime startsAt, OffsetDateTime endsAt) {
        jdbc.update("""
                insert into competition_stages (id, created_at, competition_id, stage_type, starts_at, ends_at)
                values (gen_random_uuid(), now(), ?, 'SUBMISSION', ?, ?)
                """, competitionId, startsAt, endsAt);
    }

    private UUID insertRuleSet(UUID competitionId, int version, OffsetDateTime publishedAt, boolean deleted) {
        return jdbc.queryForObject("""
                insert into rule_sets (id, created_at, competition_id, version_number, eligible_start_year,
                                       eligible_end_year, published_at, deleted)
                values (gen_random_uuid(), now(), ?, ?, 2022, 2026, ?, ?) returning id
                """, UUID.class, competitionId, version, publishedAt, deleted);
    }

    private UUID insertBlock(UUID ruleSetId, String code, int maxScore) {
        return jdbc.queryForObject("""
                insert into criterion_blocks (id, created_at, rule_set_id, code, title, max_score)
                values (gen_random_uuid(), now(), ?, ?, '{"en":"Test block"}', ?) returning id
                """, UUID.class, ruleSetId, code, maxScore);
    }

    private UUID insertCriterion(UUID blockId, UUID parentId, String code, String scoringType, int sortOrder) {
        return jdbc.queryForObject("""
                insert into criteria (id, created_at, block_id, parent_id, code, title, scoring_type, sort_order)
                values (gen_random_uuid(), now(), ?, ?, ?, '{"en":"Test criterion"}', ?, ?) returning id
                """, UUID.class, blockId, parentId, code, scoringType, sortOrder);
    }

    private void link(UUID criterionId, UUID nominationId) {
        jdbc.update("""
                insert into criterion_nominations (id, created_at, criterion_id, nomination_id)
                values (gen_random_uuid(), now(), ?, ?)
                """, criterionId, nominationId);
    }

    private record StageWindow(String type, OffsetDateTime startsAt, OffsetDateTime endsAt) {
    }
}
