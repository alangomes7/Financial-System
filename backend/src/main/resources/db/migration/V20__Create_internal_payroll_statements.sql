CREATE TABLE payroll_recipients (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    document VARCHAR(30),
    contact VARCHAR(120),
    notes VARCHAR(1000),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NOT NULL REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ
);

CREATE INDEX idx_payroll_recipients_name ON payroll_recipients(name);

CREATE TABLE payroll_periods (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES payroll_recipients(id),
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    payment_date DATE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'ISSUED', 'CORRECTED', 'CANCELLED')),
    gross_amount NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (gross_amount >= 0),
    additions_amount NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (additions_amount >= 0),
    deductions_amount NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (deductions_amount >= 0),
    net_amount NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (net_amount >= 0),
    description VARCHAR(1000),
    created_by UUID NOT NULL REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ,
    CONSTRAINT chk_payroll_period_dates CHECK (period_end >= period_start),
    CONSTRAINT uq_payroll_period_recipient_dates UNIQUE (recipient_id, period_start, period_end)
);

CREATE INDEX idx_payroll_periods_date ON payroll_periods(period_start, period_end);

CREATE TABLE payroll_statement_history (
    id UUID PRIMARY KEY,
    period_id UUID NOT NULL REFERENCES payroll_periods(id),
    action VARCHAR(30) NOT NULL CHECK (action IN ('CREATED', 'ISSUED', 'CORRECTED', 'CANCELLED', 'PDF_GENERATED')),
    actor_id UUID NOT NULL REFERENCES users(id),
    details VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_payroll_statement_history_period ON payroll_statement_history(period_id, created_at DESC);
