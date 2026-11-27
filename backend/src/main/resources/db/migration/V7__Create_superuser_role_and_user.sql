-- V7__Create_superuser_role_and_user.sql
-- Create SUPERUSER role and initial superuser (developer access)

INSERT INTO roles (id, name) VALUES
    ('00000000-0000-0000-0000-000000000003', 'SUPERUSER')
ON CONFLICT (name) DO NOTHING;

INSERT INTO users (id, full_name, email, password_hash, is_active, created_at, updated_at) VALUES
    (
        '00000000-0000-0000-0000-000000000099',
        'Super User Developer',
        'dev@financial.com',
        '$argon2id$v=19$m=16384,t=2,p=1$W3tPBKrsapxctEZ7sLH9Vw$fQ3ngL4col9/1T5g0LTeQQ+vDHEUvzMYdiGWOoCiaDM',
        TRUE,
        CURRENT_TIMESTAMP,
        CURRENT_TIMESTAMP
    )
ON CONFLICT (email) DO NOTHING;

INSERT INTO user_roles (user_id, role_id) VALUES
    ('00000000-0000-0000-0000-000000000099', '00000000-0000-0000-0000-000000000003'),
    ('00000000-0000-0000-0000-000000000099', '00000000-0000-0000-0000-000000000001')
ON CONFLICT (user_id, role_id) DO NOTHING;
