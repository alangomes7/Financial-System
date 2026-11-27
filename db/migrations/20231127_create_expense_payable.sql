-- Migration: create expense, payable, attachment, recurrence, payment tables
-- Run with your DB migration tool (e.g., goose or sql-migrate)

CREATE EXTENSION IF NOT EXISTS "pgcrypto"; -- for gen_random_uuid()

CREATE TABLE recurrence_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    frequency VARCHAR(20) NOT NULL,
    interval INT NOT NULL DEFAULT 1,
    end_date TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE expenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category VARCHAR(100) NOT NULL,
    supplier VARCHAR(200) NOT NULL,
    amount_cents BIGINT NOT NULL,
    issue_date DATE NOT NULL,
    due_date DATE NOT NULL,
    recurring BOOLEAN NOT NULL DEFAULT FALSE,
    recurrence_id UUID NULL REFERENCES recurrence_rules(id) ON DELETE SET NULL,
    status SMALLINT NOT NULL DEFAULT 0, -- maps to ExpenseStatus enum
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    deleted_at TIMESTAMP NULL
);

CREATE TABLE payables (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    expense_id UUID NOT NULL REFERENCES expenses(id) ON DELETE CASCADE,
    amount_cents BIGINT NOT NULL,
    due_date DATE NOT NULL,
    status SMALLINT NOT NULL DEFAULT 0, -- maps to PayableStatus enum
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    deleted_at TIMESTAMP NULL
);

CREATE TABLE attachments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    file_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    url VARCHAR(500) NOT NULL,
    owner_id UUID NOT NULL,
    expense_id UUID NULL REFERENCES expenses(id) ON DELETE SET NULL,
    payable_id UUID NULL REFERENCES payables(id) ON DELETE SET NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payable_id UUID NOT NULL REFERENCES payables(id) ON DELETE CASCADE,
    amount_cents BIGINT NOT NULL,
    paid_at TIMESTAMP NOT NULL DEFAULT now(),
    method VARCHAR(50),
    reference VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT now()
);

-- Indexes for fast look‑ups
CREATE INDEX idx_expenses_category ON expenses(category);
CREATE INDEX idx_payables_status ON payables(status);
CREATE INDEX idx_payments_payable_id ON payments(payable_id);
