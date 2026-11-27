-- V1 created the core user identity fields; this migration adds authentication fields.
ALTER TABLE users ADD COLUMN password_hash VARCHAR(255);
UPDATE users SET password_hash = '' WHERE password_hash IS NULL;
ALTER TABLE users ALTER COLUMN password_hash SET NOT NULL;
ALTER TABLE users ADD COLUMN role VARCHAR(50) NOT NULL DEFAULT 'CUSTOMER';
ALTER TABLE users ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role ON users(role);
