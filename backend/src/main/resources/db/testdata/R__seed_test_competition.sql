-- Development only. All dependent rows are inserted with the competition on first run.
-- UUIDs derived from the seed IDs are deterministic and scoped to this configuration.
WITH inserted_competition AS (
    INSERT INTO competitions (id, created_at, title, start_year, end_year, status)
    VALUES ('6cb2fe03-6ecb-4a9e-9a8d-adcb436ba781', CURRENT_TIMESTAMP,
            '{"kk":"AITU Awards 2026–2027 сынақ байқауы","ru":"Тестовый конкурс AITU Awards 2026–2027","en":"AITU Awards 2026–2027 Test Competition"}',
            2026, 2027, 'PUBLISHED')
    ON CONFLICT (id) DO NOTHING
    RETURNING id, created_at
),
stage_seed(stage_type, starts_offset, ends_offset) AS (
    VALUES
        ('SUBMISSION',         INTERVAL '-1 day',   INTERVAL '90 days'),
        ('COMPLETENESS_CHECK', INTERVAL '90 days',  INTERVAL '97 days'),
        ('EXPERT_REVIEW',      INTERVAL '97 days',  INTERVAL '118 days'),
        ('COMMISSION',         INTERVAL '118 days', INTERVAL '125 days'),
        ('APPEAL',             INTERVAL '125 days', INTERVAL '132 days'),
        ('PUBLICATION',        INTERVAL '132 days', INTERVAL '133 days')
),
inserted_stages AS (
    INSERT INTO competition_stages (id, created_at, competition_id, stage_type, starts_at, ends_at)
    SELECT md5(competition.id || ':stage:' || seed.stage_type)::uuid, competition.created_at, competition.id,
           seed.stage_type, competition.created_at + seed.starts_offset, competition.created_at + seed.ends_offset
    FROM inserted_competition competition CROSS JOIN stage_seed seed
),
nomination_seed(code, passing_score, requires_application, description) AS (
    VALUES
        ('YOUNG_FACULTY', 30, TRUE,
         '{"kk":"AITU-да 1–3 жыл үздіксіз еңбек өтілі бар оқытушылар мен аға оқытушыларға арналған.","ru":"Для преподавателей и старших преподавателей с непрерывным стажем работы в AITU от 1 до 3 лет.","en":"For teachers and senior lecturers with 1–3 years of continuous service at AITU."}'::jsonb),
        ('EXCELLENCE_TEACHING', 50, TRUE,
         '{"kk":"Кемінде 3 жыл өтілі бар аға оқытушыларға немесе кемінде 1 жыл өтілі бар ассистент-профессорларға арналған. Сауалнама нәтижесі кемінде 70 балл.","ru":"Для старших преподавателей со стажем от 3 лет или ассистент-профессоров со стажем от 1 года. Результат анкетирования — от 70 баллов.","en":"For senior lecturers with at least 3 years or assistant professors with at least 1 year in the position. The survey score is at least 70."}'),
        ('DISTINGUISHED_PROFESSOR', 50, TRUE,
         '{"kk":"Тұрақты нәтижелері бар және академиялық қоғамдастыққа қатысатын ассистент-профессорларға, қауымдастырылған профессорларға және профессорларға арналған.","ru":"Для ассистент-профессоров, ассоциированных профессоров и профессоров с устойчивыми показателями и участием в академическом сообществе.","en":"For assistant professors, associate professors and professors with consistent results and involvement in the academic community."}'),
        ('STUDENT_CHOICE', 0, FALSE,
         '{"kk":"«Білім алушылар көзімен оқытушы» сауалнамасы бойынша автоматты түрде анықталады.","ru":"Определяется автоматически по анкетированию «Преподаватель глазами обучающихся».","en":"Selected automatically from the Teacher Through Students’ Eyes survey."}')
),
inserted_nominations AS (
    INSERT INTO nominations (id, created_at, competition_id, dictionary_id, title, description,
                             passing_score, requires_application)
    SELECT md5(competition.id || ':nomination:' || seed.code)::uuid, competition.created_at, competition.id,
           dictionary.id, dictionary.title, seed.description, seed.passing_score, seed.requires_application
    FROM inserted_competition competition CROSS JOIN nomination_seed seed
    JOIN dictionaries dictionary ON dictionary.type = 'NOMINATION' AND dictionary.code = seed.code
    RETURNING id, created_at, dictionary_id
),
eligibility_seed(code, rule_type, params, description, sort_order) AS (
    VALUES
        ('YOUNG_FACULTY', 'ALLOWED_POSITIONS', '{"positions":["TEACHER","SENIOR_LECTURER"]}'::jsonb,
         '{"kk":"Оқытушы немесе аға оқытушы.","ru":"Преподаватель или старший преподаватель.","en":"Teacher or senior lecturer."}'::jsonb, 1),
        ('YOUNG_FACULTY', 'MIN_TENURE_YEARS', '{"minYears":1,"institution":"AITU","continuous":true}',
         '{"kk":"AITU-да кемінде 1 жыл үздіксіз еңбек өтілі.","ru":"Не менее 1 года непрерывного стажа работы в AITU.","en":"At least 1 year of continuous service at AITU."}', 2),
        ('YOUNG_FACULTY', 'MAX_TENURE_YEARS', '{"maxYears":3,"institution":"AITU","continuous":true}',
         '{"kk":"AITU-да 3 жылдан аспайтын үздіксіз еңбек өтілі.","ru":"Не более 3 лет непрерывного стажа работы в AITU.","en":"At most 3 years of continuous service at AITU."}', 3),
        ('EXCELLENCE_TEACHING', 'POSITION_TENURE',
         '{"alternatives":[{"position":"SENIOR_LECTURER","minYears":3},{"position":"ASSISTANT_PROFESSOR","minYears":1}]}',
         '{"kk":"Аға оқытушы лауазымында кемінде 3 жыл немесе ассистент-профессор лауазымында кемінде 1 жыл.","ru":"Не менее 3 лет в должности старшего преподавателя или не менее 1 года в должности ассистент-профессора.","en":"At least 3 years as senior lecturer or at least 1 year as assistant professor."}', 1),
        ('EXCELLENCE_TEACHING', 'MIN_SURVEY_SCORE', '{"minScore":70}',
         '{"kk":"Сауалнама нәтижесі кемінде 70 балл.","ru":"Результат анкетирования не менее 70 баллов.","en":"Survey score of at least 70."}', 2),
        ('DISTINGUISHED_PROFESSOR', 'ALLOWED_POSITIONS',
         '{"positions":["ASSISTANT_PROFESSOR","ASSOCIATE_PROFESSOR","PROFESSOR"]}',
         '{"kk":"Ассистент-профессор, қауымдастырылған профессор немесе профессор.","ru":"Ассистент-профессор, ассоциированный профессор или профессор.","en":"Assistant professor, associate professor or professor."}', 1)
),
inserted_rules AS (
    INSERT INTO eligibility_rules (id, created_at, nomination_id, rule_type, params, description, sort_order)
    SELECT md5(nomination.id || ':eligibility:' || seed.rule_type)::uuid, nomination.created_at, nomination.id,
           seed.rule_type, seed.params, seed.description, seed.sort_order
    FROM inserted_nominations nomination
    JOIN dictionaries dictionary ON dictionary.id = nomination.dictionary_id
    JOIN eligibility_seed seed ON seed.code = dictionary.code
),
inserted_rule_set AS (
    INSERT INTO rule_sets (id, created_at, competition_id, version_number,
                           eligible_start_year, eligible_end_year, published_at)
    SELECT '6cb2fe03-6ecb-4a9e-9a8d-adcb436ba782', created_at, id, 1, 2022, 2026, created_at
    FROM inserted_competition
    RETURNING id, created_at
),
block_seed(code, title, max_score, sort_order) AS (
    VALUES
        ('I', '{"kk":"Академиялық қызмет","ru":"Академическая деятельность","en":"Academic activity"}'::jsonb, 40, 1),
        ('II', '{"kk":"Оқу-әдістемелік қызмет","ru":"Учебно-методическая деятельность","en":"Teaching and methodological activity"}', 50, 2),
        ('III', '{"kk":"Ұйымдастыру-әдістемелік қызмет","ru":"Организационно-методическая деятельность","en":"Organisational and methodological activity"}', 10, 3)
),
inserted_blocks AS (
    INSERT INTO criterion_blocks (id, created_at, rule_set_id, code, title, max_score, sort_order)
    SELECT md5(rule_set.id || ':block:' || seed.code)::uuid, rule_set.created_at, rule_set.id,
           seed.code, seed.title, seed.max_score, seed.sort_order
    FROM inserted_rule_set rule_set CROSS JOIN block_seed seed
    RETURNING id, created_at, code
),
-- The prototype shows the same top-level criteria for the three application nominations.
-- The task excludes I.1 and I.2 for Young Faculty. Student Choice uses only survey results.
-- See the frontend prototype and AI business rule BR-03 for nominee evidence and office confirmation.
-- MANUAL preserves the prototype's expert-entered score where the detailed scoring formula is unavailable.
-- Numbered subcriteria, alternate score rows and counts require Appendix B.
criterion_seed(block_code, code, title, scoring_type, score, max_score, sort_order,
               evidence_required, confirmation_source, nomination_codes) AS (
    VALUES
        ('I', '1', '{"kk":"Бейін бойынша ғылыми дәреже / PhD / доктор","ru":"Ученая степень / PhD / доктор по профилю","en":"Academic degree (PhD / Doctor) in the field"}'::jsonb,
         'FIXED', 5, 5, 1, TRUE, 'NOMINEE', ARRAY['EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('I', '2', '{"kk":"Ғылыми атақ: профессор – 5, қауымдастырылған профессор – 3","ru":"Ученое звание: профессор – 5, ассоциированный профессор – 3","en":"Academic title: Professor – 5, Associate Professor – 3"}',
         'SINGLE_CHOICE', NULL, 5, 2, TRUE, 'NOMINEE', ARRAY['EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('I', '3', '{"kk":"Оқыту сапасы: сауалнама 80–100 – 5, 50–79 – 2","ru":"Качество преподавания: опрос 80–100 – 5, 50–79 – 2","en":"Teaching quality: survey 80–100 – 5, 50–79 – 2"}',
         'SINGLE_CHOICE', NULL, 5, 3, FALSE, 'SOCIOLOGIST', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('I', '4', '{"kk":"Білім алушылардың үлгерімі: үлгерім пайызы және сапа / GPA","ru":"Успеваемость обучающихся: % успеваемости и качество / GPA","en":"Student performance: success rate and quality / GPA"}',
         'MANUAL', NULL, 6, 4, FALSE, 'REGISTRAR', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('I', '5', '{"kk":"Студенттермен жұмыс: жеңімпаздар / жүлдегерлер – 5, номинанттар – 3","ru":"Работа со студентами: победители / призеры – 5, номинанты – 3","en":"Work with students: winners / prize holders – 5, nominees – 3"}',
         'MAX', NULL, 5, 5, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('I', '6', '{"kk":"Интернационалдандыру: ұтқырлық, шақырылған оқыту, халықаралық жобалар","ru":"Интернационализация: мобильность, приглашенное преподавание, проекты","en":"Internationalisation: mobility, guest teaching, international projects"}',
         'MANUAL', NULL, 9, 6, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('I', '7', '{"kk":"Біліктілікті арттыру, соңғы 3 жылда кемінде 72 сағат","ru":"Повышение квалификации, не менее 72 часов за 3 года","en":"Professional development, 72+ hours in the last 3 years"}',
         'FIXED', 5, 5, 7, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('II', '1', '{"kk":"Электрондық оқу ресурстары: MOOC, e-course, бейнедәрістер","ru":"Электронные учебные ресурсы: MOOC, e-course, видеолекции","en":"E-learning resources: MOOC, e-course, video lectures"}',
         'MANUAL', NULL, 14, 1, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('II', '2', '{"kk":"Оқу материалдары: оқулықтар, құралдар, авторлық курс, силлабустар","ru":"Учебные материалы: учебники, пособия, авторский курс, силлабусы","en":"Teaching materials: textbooks, guides, authored course, syllabi"}',
         'MANUAL', NULL, 30, 2, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('II', '3', '{"kk":"Университет деңгейіндегі ашық сабақтар","ru":"Открытые занятия университетского уровня","en":"University-level open classes"}',
         'MANUAL', NULL, 3, 3, FALSE, 'UMO', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('II', '4', '{"kk":"Білім беру бағдарламаларын әзірлеу","ru":"Разработка образовательных программ","en":"Development of educational programmes"}',
         'MANUAL', NULL, 3, 4, FALSE, 'SCHOOL_DIRECTOR', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('III', '1', '{"kk":"Әдістемелік семинарлар, шеберлік сыныптары, тренингтер","ru":"Методические семинары, мастер-классы, тренинги","en":"Methodological seminars, master classes, trainings"}',
         'MANUAL', NULL, 5, 1, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR']),
        ('III', '2', '{"kk":"Білім беру іс-шараларына баяндамамен қатысу","ru":"Участие в образовательных мероприятиях с докладом","en":"Participation in educational events with a talk"}',
         'MANUAL', NULL, 5, 2, TRUE, 'NOMINEE', ARRAY['YOUNG_FACULTY', 'EXCELLENCE_TEACHING', 'DISTINGUISHED_PROFESSOR'])
),
inserted_criteria AS (
    INSERT INTO criteria (id, created_at, block_id, code, title, scoring_type, score, max_score, sort_order,
                          evidence_required, confirmation_source)
    SELECT md5(block.id || ':criterion:' || seed.code)::uuid, block.created_at, block.id, seed.code,
           seed.title, seed.scoring_type, seed.score, seed.max_score, seed.sort_order,
           seed.evidence_required, seed.confirmation_source
    FROM inserted_blocks block JOIN criterion_seed seed ON seed.block_code = block.code
    RETURNING id, block_id, code, created_at
)
INSERT INTO criterion_nominations (id, created_at, criterion_id, nomination_id)
SELECT md5(criterion.id || ':nomination:' || nomination.id)::uuid, criterion.created_at, criterion.id, nomination.id
FROM inserted_criteria criterion
JOIN inserted_blocks block ON block.id = criterion.block_id
JOIN criterion_seed seed ON seed.block_code = block.code AND seed.code = criterion.code
JOIN dictionaries dictionary ON dictionary.type = 'NOMINATION' AND dictionary.code = ANY(seed.nomination_codes)
JOIN inserted_nominations nomination ON nomination.dictionary_id = dictionary.id;
