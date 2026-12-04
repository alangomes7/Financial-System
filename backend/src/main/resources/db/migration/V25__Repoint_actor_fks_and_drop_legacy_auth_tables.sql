-- V25__Repoint_actor_fks_and_drop_legacy_auth_tables.sql
-- Repoint remaining actor/audit UUID foreign keys from legacy users(id) to auth_accounts(id),
-- then retire legacy accounts, user_roles, roles, and users tables.

DROP TABLE IF EXISTS accounts;
DROP TABLE IF EXISTS user_roles;
DROP TABLE IF EXISTS roles;

DO $$
DECLARE
    fk RECORD;
    del_clause TEXT;
BEGIN
    FOR fk IN
        SELECT
            c.conname,
            c.conrelid::regclass AS table_name,
            a.attname AS column_name,
            a.attnotnull AS is_not_null
        FROM pg_constraint c
        JOIN pg_attribute a
          ON a.attrelid = c.conrelid
         AND a.attnum = ANY(c.conkey)
        WHERE c.contype = 'f'
          AND c.confrelid = 'users'::regclass
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', fk.table_name, fk.conname);
        del_clause := CASE WHEN fk.is_not_null THEN '' ELSE ' ON DELETE SET NULL' END;
        EXECUTE format(
            'ALTER TABLE %s ADD CONSTRAINT %I FOREIGN KEY (%I) REFERENCES auth_accounts(id)%s',
            fk.table_name,
            fk.conname || '_auth_account',
            fk.column_name,
            del_clause
        );
    END LOOP;
END $$;

DROP TABLE IF EXISTS users;
