CREATE TABLE expense_categories (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_expense_categories_name_lower ON expense_categories (LOWER(name));

INSERT INTO expense_categories (id, name, description, is_active) VALUES
    ('10000000-0000-0000-0000-000000000001', 'Aluguel', 'Aluguel de imóveis e espaços operacionais', TRUE),
    ('10000000-0000-0000-0000-000000000002', 'Energia e Água', 'Contas de energia elétrica, água e saneamento', TRUE),
    ('10000000-0000-0000-0000-000000000003', 'Internet e Telefonia', 'Serviços de internet, telefonia e comunicação', TRUE),
    ('10000000-0000-0000-0000-000000000004', 'Fornecedores e Insumos', 'Compras de insumos, materiais e mercadorias', TRUE),
    ('10000000-0000-0000-0000-000000000005', 'Serviços Terceirizados', 'Serviços profissionais, contabilidade e consultorias', TRUE),
    ('10000000-0000-0000-0000-000000000006', 'Impostos e Taxas', 'Tributos, licenças e taxas operacionais', TRUE),
    ('10000000-0000-0000-0000-000000000007', 'Manutenção', 'Manutenção de equipamentos, veículos e instalações', TRUE),
    ('10000000-0000-0000-0000-000000000008', 'Outras Despesas', 'Despesas operacionais diversas', TRUE);

CREATE TABLE expenses (
    id UUID PRIMARY KEY,
    category_id UUID NOT NULL REFERENCES expense_categories(id),
    supplier_id UUID NOT NULL REFERENCES suppliers(id),
    description VARCHAR(500) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    total_amount NUMERIC(19, 2) NOT NULL CHECK (total_amount > 0),
    issue_date DATE NOT NULL,
    due_date DATE NOT NULL,
    is_recurring BOOLEAN NOT NULL DEFAULT FALSE,
    recurrence_interval VARCHAR(20) CHECK (
        recurrence_interval IS NULL
        OR recurrence_interval IN ('WEEKLY', 'BIWEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY')
    ),
    recurrence_occurrences INTEGER CHECK (
        recurrence_occurrences IS NULL
        OR (recurrence_occurrences >= 2 AND recurrence_occurrences <= 60)
    ),
    status VARCHAR(20) NOT NULL CHECK (status IN ('POSTED', 'CANCELLED')),
    notes VARCHAR(1000),
    cancellation_reason VARCHAR(500),
    cancelled_at TIMESTAMPTZ,
    cancelled_by UUID REFERENCES users(id),
    created_by UUID NOT NULL REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ,
    CONSTRAINT chk_expenses_recurrence CHECK (
        (is_recurring = FALSE AND recurrence_interval IS NULL AND recurrence_occurrences IS NULL)
        OR (is_recurring = TRUE AND recurrence_interval IS NOT NULL AND recurrence_occurrences IS NOT NULL)
    ),
    CONSTRAINT chk_expenses_cancellation_details CHECK (
        status <> 'CANCELLED' OR (cancellation_reason IS NOT NULL AND cancelled_at IS NOT NULL)
    )
);

CREATE INDEX idx_expenses_supplier_issue ON expenses(supplier_id, issue_date DESC);
CREATE INDEX idx_expenses_category_issue ON expenses(category_id, issue_date DESC);
CREATE INDEX idx_expenses_status_issue ON expenses(status, issue_date DESC);

CREATE TABLE accounts_payable (
    id UUID PRIMARY KEY,
    expense_id UUID NOT NULL REFERENCES expenses(id),
    supplier_id UUID NOT NULL REFERENCES suppliers(id),
    installment_number INTEGER NOT NULL CHECK (installment_number >= 1),
    installment_count INTEGER NOT NULL CHECK (installment_count >= 1 AND installment_number <= installment_count),
    original_amount NUMERIC(19, 2) NOT NULL CHECK (original_amount > 0),
    allocated_amount NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (allocated_amount >= 0 AND allocated_amount <= original_amount),
    outstanding_amount NUMERIC(19, 2) NOT NULL CHECK (outstanding_amount >= 0 AND outstanding_amount <= original_amount),
    due_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (
        status IN ('OPEN', 'PARTIALLY_PAID', 'PAID', 'CANCELLED', 'WRITTEN_OFF')
    ),
    cancellation_reason VARCHAR(500),
    cancelled_at TIMESTAMPTZ,
    cancelled_by UUID REFERENCES users(id),
    created_by UUID NOT NULL REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ,
    CONSTRAINT uq_accounts_payable_expense_installment UNIQUE (expense_id, installment_number),
    CONSTRAINT chk_accounts_payable_cancellation_details CHECK (
        status <> 'CANCELLED' OR (cancellation_reason IS NOT NULL AND cancelled_at IS NOT NULL)
    )
);

CREATE INDEX idx_accounts_payable_expense ON accounts_payable(expense_id, installment_number);
CREATE INDEX idx_accounts_payable_supplier_due ON accounts_payable(supplier_id, due_date ASC);
CREATE INDEX idx_accounts_payable_status_due ON accounts_payable(status, due_date ASC);

ALTER TABLE payment_allocations
    ADD CONSTRAINT fk_payment_allocations_payable
    FOREIGN KEY (payable_id) REFERENCES accounts_payable(id);

CREATE INDEX idx_payment_allocations_payable ON payment_allocations(payable_id);

ALTER TABLE write_offs
    ADD CONSTRAINT fk_write_offs_payable
    FOREIGN KEY (payable_id) REFERENCES accounts_payable(id);

CREATE INDEX idx_write_offs_payable ON write_offs(payable_id);

CREATE TABLE expense_attachments (
    id UUID PRIMARY KEY,
    expense_id UUID NOT NULL REFERENCES expenses(id),
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL CHECK (file_size > 0),
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    uploaded_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_expense_attachments_expense ON expense_attachments(expense_id, created_at DESC);
