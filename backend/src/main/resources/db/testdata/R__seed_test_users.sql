-- Development only. Existing account emails are never modified.
WITH seed(email, display_name, role, password_hash) AS (
    VALUES
        ('admin@dev.local', 'Dev Administrator', 'ADMIN',
         '{argon2id}$argon2id$v=19$m=19456,t=2,p=1$8jny9SepRGu7+mub5a4bXQ$mu8h2MGQY/mTZ/F7iffS/bucN5stGe8rKTcbgZwwI3w'),
        ('expert@dev.local', 'Dev Expert', 'EXPERT',
         '{argon2id}$argon2id$v=19$m=19456,t=2,p=1$h+2YBvwMmlvgTn5sDt+TTQ$vBELVYHp9mtL7QV2xYu6jjPV2/vx1Nyf1uFFYkfBrIQ'),
        ('participant@dev.local', 'Dev Participant', 'PARTICIPANT',
         '{argon2id}$argon2id$v=19$m=19456,t=2,p=1$oRoFSHb6VsFm1/reV5bcpw$o7xbUcEGDFzNG5lNHU3ziWgg2S/sz185d9j50SckwvE')
),
inserted_users AS (
    INSERT INTO users (id, created_at, display_name, email)
    SELECT gen_random_uuid(), CURRENT_TIMESTAMP, display_name, email FROM seed
    ON CONFLICT (lower(email)) WHERE email IS NOT NULL DO NOTHING
    RETURNING id, email
),
inserted_roles AS (
    INSERT INTO user_roles (id, user_id, role, competition_id, created_at)
    SELECT gen_random_uuid(), u.id, s.role, NULL, CURRENT_TIMESTAMP
    FROM inserted_users u JOIN seed s USING (email)
)
INSERT INTO user_credentials (id, user_id, password_hash, must_change_password,
                              password_changed_at, credential_version, created_at)
SELECT gen_random_uuid(), u.id, s.password_hash, FALSE, CURRENT_TIMESTAMP, 1, CURRENT_TIMESTAMP
FROM inserted_users u JOIN seed s USING (email);
