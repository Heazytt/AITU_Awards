package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration;
import com.github.yakupovdev.aituawards.model.entity.ApplicantProfile;
import com.github.yakupovdev.aituawards.model.entity.Application;
import com.github.yakupovdev.aituawards.model.entity.ApplicationProfileSnapshot;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import com.github.yakupovdev.aituawards.model.entity.Nomination;
import com.github.yakupovdev.aituawards.model.entity.RuleSet;
import com.github.yakupovdev.aituawards.model.entity.User;
import com.github.yakupovdev.aituawards.model.enums.ApplicationStatus;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import com.github.yakupovdev.aituawards.model.enums.EmploymentType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;
import com.github.yakupovdev.aituawards.repository.ApplicantProfileRepository;
import com.github.yakupovdev.aituawards.repository.ApplicationProfileSnapshotRepository;
import com.github.yakupovdev.aituawards.repository.ApplicationRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestMicrosoftClientConfiguration.class)
@Transactional
class ApplicationConfigPostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("application");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final LocalizedText TITLE = new LocalizedText("Оқытушы", "Преподаватель", "Lecturer");
    private static final Instant SUBMITTED_AT = Instant.parse("2027-01-02T08:00:00Z");

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private ApplicantProfileRepository profiles;

    @Autowired
    private ApplicationRepository applications;

    @Autowired
    private ApplicationProfileSnapshotRepository snapshots;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        SCHEMA.register(registry);
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
    }

    @AfterAll
    static void removeTestSchema() {
        SCHEMA.drop();
    }

    @Test
    void createsPartialProfileAndRoundTripsUpdatedFields() {
        var user = user();
        var profile = profile(user);
        entityManager.flush();
        entityManager.clear();

        var saved = profiles.findByUserId(user.getId()).orElseThrow();
        assertEquals(profile.getId(), saved.getId());
        assertEquals(7, saved.getId().version());
        assertNotNull(saved.getCreatedAt());
        assertNull(saved.getUpdatedAt());
        assertFalse(Hibernate.isInitialized(saved.getUser()));
        assertEquals(user.getId(), saved.getUser().getId());
        assertNull(saved.getPosition());
        assertNull(saved.getBirthDate());
        assertNull(saved.getEmploymentType());
        assertNull(saved.getEducation());
        assertNull(saved.getTaughtDisciplines());
        assertNull(saved.getAwards());

        var position = dictionary(DictionaryType.POSITION);
        var birthDate = LocalDate.of(1990, 3, 24);
        var appointedAt = LocalDate.of(2024, 9, 1);
        var tenureStartedAt = LocalDate.of(2020, 8, 15);
        var education = JSON.readTree("""
                [{"institution":"AITU","year":2018}]
                """);
        var taughtDisciplines = JSON.readTree("""
                ["Databases","Software engineering"]
                """);
        var awards = JSON.readTree("""
                [{"title":"Teaching award"}]
                """);
        saved.setBirthDate(birthDate);
        saved.setPosition(position);
        saved.setPositionAppointedAt(appointedAt);
        saved.setAituTenureStartedAt(tenureStartedAt);
        saved.setEmploymentType(EmploymentType.FULL_TIME);
        saved.setCorporateEmail("contact@astanait.edu.kz");
        saved.setEducation(education);
        saved.setTaughtDisciplines(taughtDisciplines);
        saved.setAwards(awards);
        profile(user()).setCorporateEmail(saved.getCorporateEmail());
        entityManager.flush();
        entityManager.clear();

        var updated = profiles.findByUserId(user.getId()).orElseThrow();
        assertEquals(saved.getCreatedAt(), updated.getCreatedAt());
        assertNotNull(updated.getUpdatedAt());
        assertFalse(Hibernate.isInitialized(updated.getPosition()));
        assertEquals(position.getId(), updated.getPosition().getId());
        assertEquals(birthDate, updated.getBirthDate());
        assertEquals(appointedAt, updated.getPositionAppointedAt());
        assertEquals(tenureStartedAt, updated.getAituTenureStartedAt());
        assertEquals(EmploymentType.FULL_TIME, updated.getEmploymentType());
        assertEquals(saved.getCorporateEmail(), updated.getCorporateEmail());
        assertEquals(user.getEmail(), updated.getUser().getEmail());
        assertEquals(education, updated.getEducation());
        assertEquals(taughtDisciplines, updated.getTaughtDisciplines());
        assertEquals(awards, updated.getAwards());
    }

    @Test
    void createsDraftWithLazyLinksAndKeepsItsRuleSetWhenANewVersionIsPublished() {
        var user = user();
        var competition = competition(2026);
        var nomination = nomination(competition);
        var ruleSet = ruleSet(competition, 1);
        var draft = applications.save(draft(user, nomination, ruleSet));
        ruleSet(competition, 2);
        entityManager.flush();
        entityManager.clear();

        var saved = applications.findByApplicantIdAndCompetitionIdAndDeletedFalse(user.getId(), competition.getId())
                .orElseThrow();
        assertEquals(draft.getId(), saved.getId());
        assertEquals(ApplicationStatus.DRAFT, saved.getStatus());
        assertEquals(0L, saved.getVersion());
        assertFalse(saved.isDeleted());
        assertNull(saved.getSubmittedAt());
        assertNull(saved.getReturnedReason());
        assertFalse(Hibernate.isInitialized(saved.getApplicant()));
        assertFalse(Hibernate.isInitialized(saved.getCompetition()));
        assertFalse(Hibernate.isInitialized(saved.getNomination()));
        assertFalse(Hibernate.isInitialized(saved.getRuleSet()));
        assertEquals(user.getId(), saved.getApplicant().getId());
        assertEquals(competition.getId(), saved.getCompetition().getId());
        assertEquals(nomination.getId(), saved.getNomination().getId());
        assertEquals(ruleSet.getId(), saved.getRuleSet().getId());
        assertTrue(profiles.findByUserId(user.getId()).isEmpty());
        assertTrue(snapshots.findByApplicationId(draft.getId()).isEmpty());
    }

    @Test
    void allowsAnotherCompetitionAndAllowsReplacementAfterSoftDelete() {
        var user = user();
        var original = applications.save(draft(user, 2026));
        var otherPeriod = applications.save(draft(user, 2027));
        var competition = original.getCompetition();
        entityManager.flush();

        original.softDelete();
        entityManager.flush();
        assertTrue(applications.findByApplicantIdAndCompetitionIdAndDeletedFalse(user.getId(), competition.getId())
                .isEmpty());
        var replacement = applications.save(draft(user, original.getNomination(), original.getRuleSet()));
        entityManager.flush();
        entityManager.clear();

        var deleted = applications.findById(original.getId()).orElseThrow();
        assertTrue(deleted.isDeleted());
        assertNotNull(deleted.getDeletedAt());
        assertEquals(replacement.getId(), applications
                .findByApplicantIdAndCompetitionIdAndDeletedFalse(user.getId(), competition.getId())
                .orElseThrow().getId());
        assertEquals(otherPeriod.getId(), applications
                .findByApplicantIdAndCompetitionIdAndDeletedFalse(user.getId(), otherPeriod.getCompetition().getId())
                .orElseThrow().getId());
    }

    @Test
    void suppliesDatabaseDefaultsForASqlInsert() {
        var app = draft(user(), 2026);
        var id = UUID.randomUUID();
        entityManager.flush();
        jdbc.update("""
                insert into applications (id, created_at, applicant_id, competition_id, nomination_id, rule_set_id)
                values (:id, now(), :user, :competition, :nomination, :ruleSet)
                """, Map.of("id", id, "user", app.getApplicant().getId(), "competition", app.getCompetition().getId(),
                "nomination", app.getNomination().getId(), "ruleSet", app.getRuleSet().getId()));

        var saved = applications.findById(id).orElseThrow();
        assertEquals(ApplicationStatus.DRAFT, saved.getStatus());
        assertEquals(0L, saved.getVersion());
        assertFalse(saved.isDeleted());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsSecondNonDeletedApplicationInSameCompetition(boolean differentNomination) {
        var original = draft(user(), 2026);
        original.setStatus(ApplicationStatus.FINALIZED);
        original.setSubmittedAt(SUBMITTED_AT);
        applications.save(original);
        var nomination = differentNomination ? nomination(original.getCompetition()) : original.getNomination();
        entityManager.flush();

        assertViolation("uk_applications_active_applicant_competition", """
                insert into applications (id, created_at, applicant_id, competition_id, nomination_id, rule_set_id)
                select gen_random_uuid(), now(), applicant_id, competition_id, :nomination, rule_set_id
                from applications where id = :application
                """, Map.of("application", original.getId(), "nomination", nomination.getId()));
    }

    @Test
    void persistsOneCurrentSnapshotIndependentlyFromTheLiveProfile() {
        var user = user();
        var position = dictionary(DictionaryType.POSITION);
        var profile = profile(user);
        profile.setFullName("Original Name");
        profile.setPosition(position);
        var app = submittedApplication(user);
        var snapshot = snapshot(app);
        var originalData = snapshot.getData();
        entityManager.flush();
        entityManager.clear();

        var saved = snapshots.findByApplicationId(app.getId()).orElseThrow();
        assertFalse(Hibernate.isInitialized(saved.getApplication()));
        assertEquals(app.getId(), saved.getApplication().getId());
        assertEquals(ApplicationStatus.SUBMITTED, saved.getApplication().getStatus());
        assertEquals(SUBMITTED_AT, saved.getApplication().getSubmittedAt());
        assertEquals(originalData, saved.getData());
        assertEquals(SUBMITTED_AT, saved.getCapturedAt());
        assertNotNull(saved.getCreatedAt());
        assertNull(saved.getUpdatedAt());
        var createdAt = saved.getCreatedAt();

        var liveProfile = profiles.findByUserId(user.getId()).orElseThrow();
        liveProfile.setFullName("Updated Name");
        liveProfile.getPosition().setTitle(new LocalizedText("Аға оқытушы", "Старший преподаватель", "Senior Lecturer"));
        entityManager.flush();
        entityManager.clear();

        saved = snapshots.findByApplicationId(app.getId()).orElseThrow();
        assertEquals(originalData, saved.getData());
        assertEquals(SUBMITTED_AT, saved.getCapturedAt());
        assertNull(saved.getUpdatedAt());

        var updatedData = JSON.readTree("""
                {"fullName":"Updated Name","position":{"title":{"en":"Senior Lecturer"}}}
                """);
        var nextCapture = SUBMITTED_AT.plusSeconds(3600);
        saved.setData(updatedData);
        saved.setCapturedAt(nextCapture);
        entityManager.flush();
        entityManager.clear();

        var updated = snapshots.findByApplicationId(app.getId()).orElseThrow();
        assertEquals(snapshot.getId(), updated.getId());
        assertEquals(createdAt, updated.getCreatedAt());
        assertEquals(updatedData, updated.getData());
        assertEquals(nextCapture, updated.getCapturedAt());
        assertNotNull(updated.getUpdatedAt());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rejectsAStaleUpdateFromAnIndependentTransaction() {
        UUID id = transactions.execute(status -> applications.save(draft(user(), 2026)).getId());
        try (var staleContext = entityManagerFactory.createEntityManager();
             var winningContext = entityManagerFactory.createEntityManager()) {
            var staleTransaction = staleContext.getTransaction();
            staleTransaction.begin();
            try {
                var stale = staleContext.find(Application.class, id);
                var winningTransaction = winningContext.getTransaction();
                winningTransaction.begin();
                var winner = winningContext.find(Application.class, id);
                assertEquals(0L, stale.getVersion());
                assertEquals(stale.getVersion(), winner.getVersion());

                winner.setReturnedReason("First update");
                winningTransaction.commit();
                assertEquals(1L, winner.getVersion());

                stale.setReturnedReason("Stale update");
                assertThrows(OptimisticLockException.class, staleContext::flush);
            } finally {
                staleTransaction.rollback();
            }
        }
        var current = applications.findById(id).orElseThrow();
        assertEquals(1L, current.getVersion());
        assertEquals("First update", current.getReturnedReason());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidChanges")
    void rejectsInvalidRowsAndRestrictedDeletes(InvalidChange change) {
        var profileOwner = user();
        var profile = profile(profileOwner);
        var position = dictionary(DictionaryType.POSITION);
        profile.setPosition(position);
        var app = submittedApplication(user());
        var snapshot = snapshot(app);
        var otherPeriod = draft(user(), 2027);
        entityManager.flush();

        var ids = Map.ofEntries(
                Map.entry("profile", profile.getId()), Map.entry("profileOwner", profileOwner.getId()),
                Map.entry("position", position.getId()), Map.entry("application", app.getId()),
                Map.entry("applicant", app.getApplicant().getId()), Map.entry("nomination", app.getNomination().getId()),
                Map.entry("ruleSet", app.getRuleSet().getId()), Map.entry("snapshot", snapshot.getId()),
                Map.entry("otherNomination", otherPeriod.getNomination().getId()),
                Map.entry("otherRuleSet", otherPeriod.getRuleSet().getId()), Map.entry("missing", UUID.randomUUID()));
        assertViolation(change.constraint(), change.statement(), ids);
    }

    private static Stream<InvalidChange> invalidChanges() {
        return Stream.of(
                new InvalidChange("uk_applicant_profiles_user", """
                        insert into applicant_profiles (id, created_at, user_id)
                        values (gen_random_uuid(), now(), :profileOwner)
                        """),
                new InvalidChange("applicant_profiles_user_id_fkey",
                        "update applicant_profiles set user_id = :missing where id = :profile"),
                new InvalidChange("applicant_profiles_position_id_fkey",
                        "update applicant_profiles set position_id = :missing where id = :profile"),
                new InvalidChange("ck_applicant_profiles_employment_type",
                        "update applicant_profiles set employment_type = 'UNKNOWN' where id = :profile"),
                new InvalidChange("ck_applications_status",
                        "update applications set status = 'UNKNOWN' where id = :application"),
                new InvalidChange("fk_applications_nomination_competition",
                        "update applications set nomination_id = :otherNomination where id = :application"),
                new InvalidChange("fk_applications_rule_set_competition",
                        "update applications set rule_set_id = :otherRuleSet where id = :application"),
                new InvalidChange("uk_application_profile_snapshots_application", """
                        insert into application_profile_snapshots (id, created_at, application_id, data, captured_at)
                        select gen_random_uuid(), now(), application_id, data, captured_at
                        from application_profile_snapshots where id = :snapshot
                        """),
                new InvalidChange("application_profile_snapshots_application_id_fkey", """
                        update application_profile_snapshots set application_id = :missing where id = :snapshot
                        """),
                new InvalidChange("applicant_profiles_user_id_fkey", "delete from users where id = :profileOwner"),
                new InvalidChange("applicant_profiles_position_id_fkey", "delete from dictionaries where id = :position"),
                new InvalidChange("applications_applicant_id_fkey", "delete from users where id = :applicant"),
                new InvalidChange("fk_applications_nomination_competition", "delete from nominations where id = :nomination"),
                new InvalidChange("fk_applications_rule_set_competition", "delete from rule_sets where id = :ruleSet"),
                new InvalidChange("application_profile_snapshots_application_id_fkey",
                        "delete from applications where id = :application")
        );
    }

    @Test
    void restrictsDeletesOnEveryNewForeignKey() {
        var foreignKeys = jdbc.query("""
                select conname, confdeltype from pg_constraint
                where contype = 'f' and conrelid in (
                    'applicant_profiles'::regclass, 'applications'::regclass, 'application_profile_snapshots'::regclass
                )
                """, Map.of(), (row, index) -> Map.entry(row.getString("conname"), row.getString("confdeltype")));
        assertEquals(Map.of(
                "applicant_profiles_user_id_fkey", "r",
                "applicant_profiles_position_id_fkey", "r",
                "applications_applicant_id_fkey", "r",
                "applications_competition_id_fkey", "r",
                "fk_applications_nomination_competition", "r",
                "fk_applications_rule_set_competition", "r",
                "application_profile_snapshots_application_id_fkey", "r"
        ).entrySet(), Set.copyOf(foreignKeys));
    }

    private void assertViolation(String constraint, String statement, Map<String, ?> parameters) {
        var failure = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(statement, parameters));
        var postgresError = assertInstanceOf(PSQLException.class, failure.getMostSpecificCause());
        assertEquals(constraint, postgresError.getServerErrorMessage().getConstraint());
    }

    private User user() {
        var user = new User();
        user.setDisplayName("Test Applicant");
        user.setEmail(UUID.randomUUID() + "@example.com");
        entityManager.persist(user);
        return user;
    }

    private ApplicantProfile profile(User user) {
        var profile = new ApplicantProfile();
        profile.setUser(user);
        return profiles.save(profile);
    }

    private Competition competition(int year) {
        var competition = new Competition();
        competition.setTitle(TITLE);
        competition.setStartYear(year);
        competition.setEndYear(year + 1);
        entityManager.persist(competition);
        return competition;
    }

    private Dictionary dictionary(DictionaryType type) {
        var dictionary = new Dictionary();
        dictionary.setType(type);
        dictionary.setCode("TEST_" + UUID.randomUUID());
        dictionary.setTitle(TITLE);
        entityManager.persist(dictionary);
        return dictionary;
    }

    private Nomination nomination(Competition competition) {
        var nomination = new Nomination();
        nomination.setCompetition(competition);
        nomination.setDictionary(dictionary(DictionaryType.NOMINATION));
        nomination.setTitle(TITLE);
        nomination.setPassingScore(BigDecimal.TEN);
        entityManager.persist(nomination);
        return nomination;
    }

    private RuleSet ruleSet(Competition competition, int version) {
        var ruleSet = new RuleSet();
        ruleSet.setCompetition(competition);
        ruleSet.setVersionNumber(version);
        ruleSet.setEligibleStartYear(2022);
        ruleSet.setEligibleEndYear(2026);
        ruleSet.setPublishedAt(SUBMITTED_AT.plusSeconds(version - 1L));
        entityManager.persist(ruleSet);
        return ruleSet;
    }

    private Application draft(User user, int competitionYear) {
        var competition = competition(competitionYear);
        return draft(user, nomination(competition), ruleSet(competition, 1));
    }

    private Application draft(User user, Nomination nomination, RuleSet ruleSet) {
        var app = new Application();
        app.setApplicant(user);
        app.setCompetition(nomination.getCompetition());
        app.setNomination(nomination);
        app.setRuleSet(ruleSet);
        return app;
    }

    private Application submittedApplication(User user) {
        var app = draft(user, 2026);
        app.setStatus(ApplicationStatus.SUBMITTED);
        app.setSubmittedAt(SUBMITTED_AT);
        return applications.save(app);
    }

    private ApplicationProfileSnapshot snapshot(Application app) {
        var snapshot = new ApplicationProfileSnapshot();
        snapshot.setApplication(app);
        snapshot.setData(JSON.readTree("""
                {"fullName":"Original Name","position":{"title":{"en":"Lecturer"}}}
                """));
        snapshot.setCapturedAt(SUBMITTED_AT);
        return snapshots.save(snapshot);
    }

    private record InvalidChange(String constraint, String statement) {
        @Override
        public String toString() {
            return constraint + " / " + statement.strip().lines().findFirst().orElseThrow();
        }
    }
}
