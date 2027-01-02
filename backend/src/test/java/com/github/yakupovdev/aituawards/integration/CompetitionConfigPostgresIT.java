package com.github.yakupovdev.aituawards.integration;

import com.github.yakupovdev.aituawards.TestMicrosoftClientConfiguration;
import com.github.yakupovdev.aituawards.model.entity.Competition;
import com.github.yakupovdev.aituawards.model.entity.CompetitionStage;
import com.github.yakupovdev.aituawards.model.entity.Criterion;
import com.github.yakupovdev.aituawards.model.entity.CriterionBlock;
import com.github.yakupovdev.aituawards.model.entity.CriterionNomination;
import com.github.yakupovdev.aituawards.model.entity.Dictionary;
import com.github.yakupovdev.aituawards.model.entity.EligibilityRule;
import com.github.yakupovdev.aituawards.model.entity.Nomination;
import com.github.yakupovdev.aituawards.model.entity.RuleSet;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStageType;
import com.github.yakupovdev.aituawards.model.enums.CompetitionStatus;
import com.github.yakupovdev.aituawards.model.enums.ConfirmationSource;
import com.github.yakupovdev.aituawards.model.enums.DictionaryType;
import com.github.yakupovdev.aituawards.model.enums.EligibilityRuleType;
import com.github.yakupovdev.aituawards.model.enums.ScoringType;
import com.github.yakupovdev.aituawards.model.value.LocalizedText;
import com.github.yakupovdev.aituawards.repository.CompetitionRepository;
import com.github.yakupovdev.aituawards.repository.CompetitionStageRepository;
import com.github.yakupovdev.aituawards.repository.CriterionBlockRepository;
import com.github.yakupovdev.aituawards.repository.CriterionNominationRepository;
import com.github.yakupovdev.aituawards.repository.CriterionRepository;
import com.github.yakupovdev.aituawards.repository.DictionaryRepository;
import com.github.yakupovdev.aituawards.repository.EligibilityRuleRepository;
import com.github.yakupovdev.aituawards.repository.NominationRepository;
import com.github.yakupovdev.aituawards.repository.RuleSetRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestMicrosoftClientConfiguration.class)
@Transactional
class CompetitionConfigPostgresIT {

    private static final PostgresTestSchema SCHEMA = new PostgresTestSchema("competition");
    private static final LocalizedText TITLE = new LocalizedText(
            "Жас оқытушы", "Молодой преподаватель", "Young Faculty");
    private static final LocalizedText UPDATED_TITLE = new LocalizedText(
            "Педагог", "Педагог", "Faculty");
    private static final Instant START = Instant.parse("2026-11-01T08:00:00Z");

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private DictionaryRepository dictionaries;

    @Autowired
    private CompetitionRepository competitions;

    @Autowired
    private CompetitionStageRepository stages;

    @Autowired
    private NominationRepository nominations;

    @Autowired
    private EligibilityRuleRepository eligibilityRules;

    @Autowired
    private RuleSetRepository ruleSets;

    @Autowired
    private CriterionBlockRepository blocks;

    @Autowired
    private CriterionRepository criteria;

    @Autowired
    private CriterionNominationRepository applicability;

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
    void roundTripsConfigurationAndKeepsPeriodsVersionsAndNominationTitlesIndependent() {
        Competition competition = competition(2026);
        for (CompetitionStageType type : CompetitionStageType.values()) {
            stages.save(stage(competition, type));
        }
        Dictionary dictionary = dictionary("YOUNG_FACULTY");
        Nomination young = nomination(competition, dictionary);
        Nomination teaching = nomination(competition, dictionary("EXCELLENCE_TEACHING"));
        var params = JsonMapper.builder().build().readTree("""
                {"alternatives":[{"position":"SENIOR_LECTURER","minYears":3},
                                 {"position":"ASSISTANT_PROFESSOR","minYears":1}]}
                """);
        var rule = new EligibilityRule();
        rule.setNomination(young);
        rule.setRuleType(EligibilityRuleType.POSITION_TENURE);
        rule.setParams(params);
        rule.setDescription(TITLE);
        eligibilityRules.save(rule);

        RuleSet firstVersion = ruleSet(competition, 1);
        firstVersion.setPublishedAt(START);
        CriterionBlock first = block(firstVersion, "I", 40);
        block(firstVersion, "II", 50);
        block(firstVersion, "III", 10);
        Criterion group = criterion(first, null, "4", ScoringType.SUM);
        Criterion subgroup = criterion(first, group, "4.1", ScoringType.MAX);
        Criterion achievement = criterion(first, subgroup, "4.1.1", ScoringType.FIXED);
        achievement.setScore(new BigDecimal("1.50"));
        achievement.setMaxCount(3);
        achievement.setEvidenceRequired(true);
        achievement.setConfirmationSource(ConfirmationSource.UMO);
        var firstLink = applicability.save(new CriterionNomination(achievement, young));
        var secondLink = applicability.save(new CriterionNomination(achievement, teaching));

        RuleSet secondVersion = ruleSet(competition, 2);
        CriterionBlock replacement = block(secondVersion, "I", 35);
        Criterion replacementCriterion = criterion(replacement, null, "4", ScoringType.MANUAL);
        applicability.save(new CriterionNomination(replacementCriterion, young));

        Competition nextCompetition = competition(2027);
        nextCompetition.setCopiedFrom(competition);
        Nomination nextNomination = nomination(nextCompetition, dictionary);
        nextNomination.setTitle(UPDATED_TITLE);
        nextNomination.setPassingScore(new BigDecimal("35.00"));
        RuleSet nextVersion = ruleSet(nextCompetition, 1);
        CriterionBlock nextBlock = block(nextVersion, "I", 25);
        Criterion nextCriterion = criterion(nextBlock, null, "4", ScoringType.SUM);
        applicability.save(new CriterionNomination(nextCriterion, nextNomination));
        dictionary.setTitle(UPDATED_TITLE);

        entityManager.flush();
        entityManager.clear();

        Competition savedCompetition = competitions.findById(competition.getId()).orElseThrow();
        assertEquals(CompetitionStatus.DRAFT, savedCompetition.getStatus());
        assertEquals(TITLE, savedCompetition.getTitle());
        Competition savedCopy = competitions.findById(nextCompetition.getId()).orElseThrow();
        assertEquals(savedCompetition.getId(), savedCopy.getCopiedFrom().getId());
        assertEquals(2027, savedCopy.getStartYear());

        var savedStages = stages.findAll();
        assertEquals(6, savedStages.size());
        assertEquals(List.of(CompetitionStageType.values()),
                savedStages.stream().map(CompetitionStage::getStageType).sorted().toList());
        assertTrue(savedStages.stream().allMatch(stage -> stage.getStartsAt().equals(START)
                && stage.getEndsAt().equals(START.plus(1, ChronoUnit.HOURS))));

        Nomination savedYoung = nominations.findById(young.getId()).orElseThrow();
        assertFalse(Hibernate.isInitialized(savedYoung.getDictionary()));
        assertEquals("TEST_YOUNG_FACULTY", savedYoung.getDictionary().getCode());
        assertEquals(UPDATED_TITLE, savedYoung.getDictionary().getTitle());
        assertEquals(TITLE, savedYoung.getTitle());
        assertEquals(new BigDecimal("30.00"), savedYoung.getPassingScore());
        assertTrue(savedYoung.isRequiresApplication());
        Nomination savedNextNomination = nominations.findById(nextNomination.getId()).orElseThrow();
        assertEquals(nextCompetition.getId(), savedNextNomination.getCompetition().getId());
        assertEquals(UPDATED_TITLE, savedNextNomination.getTitle());
        assertEquals(new BigDecimal("35.00"), savedNextNomination.getPassingScore());

        EligibilityRule savedRule = eligibilityRules.findById(rule.getId()).orElseThrow();
        assertEquals(EligibilityRuleType.POSITION_TENURE, savedRule.getRuleType());
        assertEquals(params, savedRule.getParams());
        assertEquals(TITLE, savedRule.getDescription());
        assertEquals(young.getId(), savedRule.getNomination().getId());

        var savedVersion = ruleSets.findById(firstVersion.getId()).orElseThrow();
        assertEquals(START, savedVersion.getPublishedAt());
        assertEquals(2022, savedVersion.getEligibleStartYear());
        assertEquals(2026, savedVersion.getEligibleEndYear());
        assertNull(ruleSets.findById(secondVersion.getId()).orElseThrow().getPublishedAt());
        assertEquals(2, ruleSets.findById(secondVersion.getId()).orElseThrow().getVersionNumber());
        assertEquals(nextCompetition.getId(),
                ruleSets.findById(nextVersion.getId()).orElseThrow().getCompetition().getId());
        assertEquals(List.of(new BigDecimal("40.00"), new BigDecimal("50.00"), new BigDecimal("10.00")),
                entityManager.createQuery("""
                        select block.maxScore from CriterionBlock block
                        where block.ruleSet.id = :version order by block.code
                        """, BigDecimal.class).setParameter("version", firstVersion.getId()).getResultList());
        assertEquals(new BigDecimal("35.00"), blocks.findById(replacement.getId()).orElseThrow().getMaxScore());
        assertEquals(new BigDecimal("25.00"), blocks.findById(nextBlock.getId()).orElseThrow().getMaxScore());

        Criterion savedAchievement = criteria.findById(achievement.getId()).orElseThrow();
        assertFalse(Hibernate.isInitialized(savedAchievement.getParent()));
        assertEquals("4.1.1", savedAchievement.getCode());
        assertEquals("4.1", savedAchievement.getParent().getCode());
        assertEquals("4", savedAchievement.getParent().getParent().getCode());
        assertNull(savedAchievement.getParent().getParent().getParent());
        assertEquals(ScoringType.SUM, savedAchievement.getParent().getParent().getScoringType());
        assertEquals(ScoringType.MANUAL, criteria.findById(replacementCriterion.getId()).orElseThrow().getScoringType());
        assertEquals(new BigDecimal("1.50"), savedAchievement.getScore());
        assertEquals(3, savedAchievement.getMaxCount());
        assertTrue(savedAchievement.isEvidenceRequired());
        assertEquals(ConfirmationSource.UMO, savedAchievement.getConfirmationSource());
        assertEquals(achievement.getId(), applicability.findById(firstLink.getId()).orElseThrow().getCriterion().getId());
        assertEquals(young.getId(), applicability.findById(firstLink.getId()).orElseThrow().getNomination().getId());
        assertEquals(teaching.getId(), applicability.findById(secondLink.getId()).orElseThrow().getNomination().getId());
    }

    @Test
    void baseFieldsFollowEachLifecycleAndSoftDeletedNominationAllowsANewActiveRecord() {
        var competition = competition(2026);
        var stage = stages.save(stage(competition, CompetitionStageType.SUBMISSION));
        var dictionary = dictionary("YOUNG_FACULTY");
        var nomination = nomination(competition, dictionary);
        var criterion = criterion(block(ruleSet(competition, 1), "I", 40), null, "1", ScoringType.SUM);
        var link = applicability.save(new CriterionNomination(criterion, nomination));
        entityManager.flush();
        entityManager.clear();

        var savedStage = stages.findById(stage.getId()).orElseThrow();
        var savedDictionary = dictionaries.findById(dictionary.getId()).orElseThrow();
        var savedLink = applicability.findById(link.getId()).orElseThrow();
        assertEquals(7, savedStage.getId().version());
        assertEquals(7, savedDictionary.getId().version());
        assertEquals(7, savedLink.getId().version());
        assertNotNull(savedLink.getCreatedAt());
        assertNull(savedStage.getUpdatedAt());
        assertNull(savedDictionary.getUpdatedAt());
        Instant stageCreatedAt = savedStage.getCreatedAt();
        Instant dictionaryCreatedAt = savedDictionary.getCreatedAt();
        assertNotNull(stageCreatedAt);
        assertNotNull(dictionaryCreatedAt);

        savedStage.setEndsAt(START.plus(2, ChronoUnit.HOURS));
        var archivedNomination = nominations.findById(nomination.getId()).orElseThrow();
        archivedNomination.softDelete();
        entityManager.flush();
        var replacement = nomination(savedStage.getCompetition(), savedDictionary);
        savedDictionary.softDelete();
        entityManager.flush();
        entityManager.clear();

        var updatedStage = stages.findById(stage.getId()).orElseThrow();
        var deletedDictionary = dictionaries.findById(dictionary.getId()).orElseThrow();
        assertNotNull(updatedStage.getUpdatedAt());
        assertEquals(stageCreatedAt, updatedStage.getCreatedAt());
        assertEquals(dictionaryCreatedAt, deletedDictionary.getCreatedAt());
        assertTrue(deletedDictionary.isDeleted());
        assertNotNull(deletedDictionary.getUpdatedAt());
        assertNotNull(deletedDictionary.getDeletedAt());
        assertTrue(nominations.findById(nomination.getId()).orElseThrow().isDeleted());
        assertFalse(nominations.findById(replacement.getId()).orElseThrow().isDeleted());

        deletedDictionary.restore();
        entityManager.flush();
        entityManager.refresh(deletedDictionary);
        assertFalse(deletedDictionary.isDeleted());
        assertNull(deletedDictionary.getDeletedAt());
        assertEquals(dictionaryCreatedAt, deletedDictionary.getCreatedAt());
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from information_schema.columns
                where table_schema = :schema and (
                    (table_name = 'criterion_nominations' and column_name in ('updated_at', 'deleted_at', 'deleted'))
                    or (table_name = 'competition_stages' and column_name in ('deleted_at', 'deleted'))
                )
                """, Map.of("schema", SCHEMA.name()), Integer.class));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidChanges")
    void rejectsInvalidConfiguration(String constraint, String statement) {
        var competition = competition(2026);
        var stage = stages.save(stage(competition, CompetitionStageType.SUBMISSION));
        var dictionary = dictionary("YOUNG_FACULTY");
        var nomination = nomination(competition, dictionary);
        var version = ruleSet(competition, 1);
        var block = block(version, "I", 40);
        var otherBlock = block(version, "II", 50);
        var criterion = criterion(block, null, "4", ScoringType.SUM);
        var parent = criterion(otherBlock, null, "1", ScoringType.SUM);
        var link = applicability.save(new CriterionNomination(criterion, nomination));
        dictionary.softDelete();
        version.softDelete();
        entityManager.flush();

        var ids = Map.of("competition", competition.getId(), "stage", stage.getId(),
                "dictionary", dictionary.getId(), "nomination", nomination.getId(), "version", version.getId(),
                "block", block.getId(), "criterion", criterion.getId(), "parent", parent.getId(),
                "link", link.getId(), "missing", UUID.randomUUID());
        var failure = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(statement, ids));
        var postgresError = assertInstanceOf(PSQLException.class, failure.getMostSpecificCause());
        assertEquals(constraint, postgresError.getServerErrorMessage().getConstraint());
    }

    private static Stream<Arguments> invalidChanges() {
        return Stream.of(
                Arguments.of("uk_dictionaries_type_code", """
                        insert into dictionaries (id, created_at, type, code, title)
                        select gen_random_uuid(), now(), type, code, title from dictionaries where id = :dictionary
                        """),
                Arguments.of("uk_competition_stages_type", """
                        insert into competition_stages (id, created_at, competition_id, stage_type, starts_at, ends_at)
                        select gen_random_uuid(), now(), competition_id, stage_type, starts_at, ends_at
                        from competition_stages where id = :stage
                        """),
                Arguments.of("ck_competition_stages_dates",
                        "update competition_stages set ends_at = starts_at where id = :stage"),
                Arguments.of("ck_competitions_years", "update competitions set end_year = start_year - 1 where id = :competition"),
                Arguments.of("ck_competitions_copied_from", "update competitions set copied_from_id = id where id = :competition"),
                Arguments.of("uk_nominations_active_dictionary", """
                        insert into nominations (id, created_at, competition_id, dictionary_id, title, passing_score)
                        select gen_random_uuid(), now(), competition_id, dictionary_id, title, passing_score
                        from nominations where id = :nomination
                        """),
                Arguments.of("ck_nominations_passing_score", "update nominations set passing_score = -1 where id = :nomination"),
                Arguments.of("uk_rule_sets_version", """
                        insert into rule_sets (id, created_at, competition_id, version_number, eligible_start_year, eligible_end_year)
                        select gen_random_uuid(), now(), competition_id, version_number, eligible_start_year, eligible_end_year
                        from rule_sets where id = :version
                        """),
                Arguments.of("ck_rule_sets_version", "update rule_sets set version_number = 0 where id = :version"),
                Arguments.of("ck_rule_sets_years", "update rule_sets set eligible_end_year = eligible_start_year - 1 where id = :version"),
                Arguments.of("uk_criterion_blocks_code", """
                        insert into criterion_blocks (id, created_at, rule_set_id, code, title, max_score)
                        select gen_random_uuid(), now(), rule_set_id, code, title, max_score
                        from criterion_blocks where id = :block
                        """),
                Arguments.of("ck_criterion_blocks_max_score", "update criterion_blocks set max_score = -1 where id = :block"),
                Arguments.of("uk_criteria_code", """
                        insert into criteria (id, created_at, block_id, code, title, scoring_type)
                        select gen_random_uuid(), now(), block_id, code, title, scoring_type
                        from criteria where id = :criterion
                        """),
                Arguments.of("ck_criteria_score", "update criteria set score = -1 where id = :criterion"),
                Arguments.of("ck_criteria_max_score", "update criteria set max_score = -1 where id = :criterion"),
                Arguments.of("ck_criteria_max_count", "update criteria set max_count = 0 where id = :criterion"),
                Arguments.of("ck_criteria_parent", "update criteria set parent_id = id where id = :criterion"),
                Arguments.of("fk_criteria_parent_block",
                        "update criteria set parent_id = :parent where id = :criterion"),
                Arguments.of("uk_criterion_nominations_pair", """
                        insert into criterion_nominations (id, created_at, criterion_id, nomination_id)
                        select gen_random_uuid(), now(), criterion_id, nomination_id from criterion_nominations where id = :link
                        """),
                Arguments.of("nominations_dictionary_id_fkey",
                        "update nominations set dictionary_id = :missing where id = :nomination"),
                Arguments.of("criterion_nominations_nomination_id_fkey",
                        "update criterion_nominations set nomination_id = :missing where id = :link")
        );
    }

    private Competition competition(int year) {
        var competition = new Competition();
        competition.setTitle(TITLE);
        competition.setStartYear(year);
        competition.setEndYear(year + 1);
        return competitions.save(competition);
    }

    private CompetitionStage stage(Competition competition, CompetitionStageType type) {
        var stage = new CompetitionStage();
        stage.setCompetition(competition);
        stage.setStageType(type);
        stage.setStartsAt(START);
        stage.setEndsAt(START.plus(1, ChronoUnit.HOURS));
        return stage;
    }

    private Dictionary dictionary(String code) {
        var dictionary = new Dictionary();
        dictionary.setType(DictionaryType.NOMINATION);
        dictionary.setCode("TEST_" + code);
        dictionary.setTitle(TITLE);
        return dictionaries.save(dictionary);
    }

    private Nomination nomination(Competition competition, Dictionary dictionary) {
        var nomination = new Nomination();
        nomination.setCompetition(competition);
        nomination.setDictionary(dictionary);
        nomination.setTitle(dictionary.getTitle());
        nomination.setPassingScore(new BigDecimal("30.00"));
        return nominations.save(nomination);
    }

    private RuleSet ruleSet(Competition competition, int versionNumber) {
        var version = new RuleSet();
        version.setCompetition(competition);
        version.setVersionNumber(versionNumber);
        version.setEligibleStartYear(2022);
        version.setEligibleEndYear(2026);
        return ruleSets.save(version);
    }

    private CriterionBlock block(RuleSet version, String code, int maxScore) {
        var block = new CriterionBlock();
        block.setRuleSet(version);
        block.setCode(code);
        block.setTitle(TITLE);
        block.setMaxScore(BigDecimal.valueOf(maxScore));
        return blocks.save(block);
    }

    private Criterion criterion(CriterionBlock block, Criterion parent, String code, ScoringType type) {
        var criterion = new Criterion();
        criterion.setBlock(block);
        criterion.setParent(parent);
        criterion.setCode(code);
        criterion.setTitle(TITLE);
        criterion.setScoringType(type);
        return criteria.save(criterion);
    }
}
