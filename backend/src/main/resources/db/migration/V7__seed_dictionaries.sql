INSERT INTO dictionaries (id, created_at, type, code, title, sort_order)
VALUES
    ('3920876f-e704-4f15-a400-9fd4ba820001', CURRENT_TIMESTAMP, 'NOMINATION', 'YOUNG_FACULTY',
     '{"kk":"Үздік жас оқытушы","ru":"Лучший молодой преподаватель","en":"Young Faculty Excellence Award"}', 1),
    ('3920876f-e704-4f15-a400-9fd4ba820002', CURRENT_TIMESTAMP, 'NOMINATION', 'EXCELLENCE_TEACHING',
     '{"kk":"Үздік оқыту тәжірибесі","ru":"За выдающиеся достижения в преподавании","en":"Excellence in Teaching Practice Award"}', 2),
    ('3920876f-e704-4f15-a400-9fd4ba820003', CURRENT_TIMESTAMP, 'NOMINATION', 'DISTINGUISHED_PROFESSOR',
     '{"kk":"Үздік профессор","ru":"Выдающийся профессор","en":"Distinguished Professor Award"}', 3),
    ('3920876f-e704-4f15-a400-9fd4ba820004', CURRENT_TIMESTAMP, 'NOMINATION', 'STUDENT_CHOICE',
     '{"kk":"Студенттер таңдауы","ru":"Выбор студентов","en":"Student Choice Award"}', 4),
    ('3920876f-e704-4f15-a400-9fd4ba820005', CURRENT_TIMESTAMP, 'POSITION', 'TEACHER',
     '{"kk":"Оқытушы","ru":"Преподаватель","en":"Teacher"}', 1),
    ('3920876f-e704-4f15-a400-9fd4ba820006', CURRENT_TIMESTAMP, 'POSITION', 'SENIOR_LECTURER',
     '{"kk":"Аға оқытушы","ru":"Старший преподаватель","en":"Senior Lecturer"}', 2),
    ('3920876f-e704-4f15-a400-9fd4ba820007', CURRENT_TIMESTAMP, 'POSITION', 'ASSISTANT_PROFESSOR',
     '{"kk":"Ассистент-профессор","ru":"Ассистент-профессор","en":"Assistant Professor"}', 3),
    ('3920876f-e704-4f15-a400-9fd4ba820008', CURRENT_TIMESTAMP, 'POSITION', 'ASSOCIATE_PROFESSOR',
     '{"kk":"Қауымдастырылған профессор","ru":"Ассоциированный профессор","en":"Associate Professor"}', 4),
    ('3920876f-e704-4f15-a400-9fd4ba820009', CURRENT_TIMESTAMP, 'POSITION', 'PROFESSOR',
     '{"kk":"Профессор","ru":"Профессор","en":"Professor"}', 5)
ON CONFLICT (type, code) DO NOTHING;
