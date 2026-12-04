-- Seed the local development SYSTEM_ADMINISTRATOR account.
-- This migration must not be applied to a production database.

INSERT INTO auth_accounts (
    id,
    account_type,
    company_id,
    display_name,
    email,
    password_hash,
    is_active
)
SELECT
    '00000000-0000-0000-0000-000000000001',
    'SYSTEM_ADMINISTRATOR',
    NULL,
    'Development Super User',
    'dev@financial.com',
    '$argon2id$v=19$m=16384,t=2,p=1$mXkYQ41kRv4zJzJ7HFizCw$AmWDWEzN5JZMFGzNfPfj5i/f84HKzPc+a7j6Bs2b5vw',
    TRUE
WHERE NOT EXISTS (
    SELECT 1
    FROM auth_accounts
    WHERE LOWER(email) = LOWER('dev@financial.com')
);
