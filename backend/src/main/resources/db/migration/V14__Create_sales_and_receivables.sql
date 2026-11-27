CREATE TABLE sales (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customers(id),
    sale_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (
        status IN ('DRAFT', 'PENDING', 'PARTIALLY_PAID', 'PAID', 'CANCELLED', 'REFUNDED')
    ),
    subtotal_amount NUMERIC(19, 2) NOT NULL CHECK (subtotal_amount >= 0),
    item_discount_total NUMERIC(19, 2) NOT NULL CHECK (item_discount_total >= 0),
    sale_discount NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (sale_discount >= 0),
    additional_charges NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (additional_charges >= 0),
    total_amount NUMERIC(19, 2) NOT NULL CHECK (total_amount > 0),
    notes VARCHAR(1000),
    cancellation_reason VARCHAR(500),
    cancelled_at TIMESTAMPTZ,
    cancelled_by UUID REFERENCES users(id),
    created_by UUID NOT NULL REFERENCES users(id),
    updated_by UUID REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ,
    CONSTRAINT chk_sales_cancellation_details CHECK (
        status <> 'CANCELLED' OR (cancellation_reason IS NOT NULL AND cancelled_at IS NOT NULL)
    )
);

CREATE INDEX idx_sales_customer_date ON sales(customer_id, sale_date DESC);
CREATE INDEX idx_sales_status_date ON sales(status, sale_date DESC);

CREATE TABLE sale_items (
    id UUID PRIMARY KEY,
    sale_id UUID NOT NULL REFERENCES sales(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES products(id),
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('PRODUCT', 'SERVICE')),
    code VARCHAR(100),
    description VARCHAR(2000) NOT NULL,
    unit VARCHAR(20),
    quantity NUMERIC(19, 4) NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(19, 4) NOT NULL CHECK (unit_price >= 0),
    gross_amount NUMERIC(19, 2) NOT NULL CHECK (gross_amount >= 0),
    discount NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (discount >= 0 AND discount <= gross_amount),
    net_amount NUMERIC(19, 2) NOT NULL CHECK (net_amount >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_sale_items_sale ON sale_items(sale_id);
CREATE INDEX idx_sale_items_product ON sale_items(product_id);

CREATE TABLE sale_installment_schedules (
    id UUID PRIMARY KEY,
    sale_id UUID NOT NULL REFERENCES sales(id) ON DELETE CASCADE,
    installment_number INTEGER NOT NULL CHECK (installment_number >= 1),
    installment_count INTEGER NOT NULL CHECK (installment_count >= 1 AND installment_number <= installment_count),
    due_date DATE NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_sale_installment_schedules_number UNIQUE (sale_id, installment_number)
);

CREATE INDEX idx_sale_installment_schedules_sale ON sale_installment_schedules(sale_id, installment_number);

CREATE TABLE accounts_receivable (
    id UUID PRIMARY KEY,
    sale_id UUID NOT NULL REFERENCES sales(id),
    customer_id UUID NOT NULL REFERENCES customers(id),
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
    CONSTRAINT uq_accounts_receivable_sale_installment UNIQUE (sale_id, installment_number)
);

CREATE INDEX idx_accounts_receivable_sale ON accounts_receivable(sale_id, installment_number);
CREATE INDEX idx_accounts_receivable_customer_due ON accounts_receivable(customer_id, due_date ASC);
CREATE INDEX idx_accounts_receivable_status_due ON accounts_receivable(status, due_date ASC);

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    direction VARCHAR(20) NOT NULL CHECK (direction IN ('RECEIPT', 'DISBURSEMENT')),
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    payment_date DATE NOT NULL,
    method VARCHAR(30) NOT NULL CHECK (
        method IN ('CASH', 'PIX', 'BANK_TRANSFER', 'CREDIT_CARD', 'DEBIT_CARD', 'BOLETO', 'OTHER')
    ),
    reference VARCHAR(255),
    is_refund BOOLEAN NOT NULL DEFAULT FALSE,
    reverses_payment_id UUID REFERENCES payments(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('POSTED', 'REVERSED')),
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_payments_date ON payments(payment_date DESC);

CREATE TABLE payment_allocations (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments(id),
    receivable_id UUID REFERENCES accounts_receivable(id),
    payable_id UUID,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_payment_allocations_single_obligation CHECK (
        (receivable_id IS NOT NULL AND payable_id IS NULL)
        OR (receivable_id IS NULL AND payable_id IS NOT NULL)
    )
);

CREATE INDEX idx_payment_allocations_payment ON payment_allocations(payment_id);
CREATE INDEX idx_payment_allocations_receivable ON payment_allocations(receivable_id);

CREATE TABLE write_offs (
    id UUID PRIMARY KEY,
    receivable_id UUID REFERENCES accounts_receivable(id),
    payable_id UUID,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    is_write_off BOOLEAN NOT NULL DEFAULT TRUE CHECK (is_write_off = TRUE),
    written_off_at DATE NOT NULL,
    reason VARCHAR(500) NOT NULL,
    actor_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_write_offs_single_obligation CHECK (
        (receivable_id IS NOT NULL AND payable_id IS NULL)
        OR (receivable_id IS NULL AND payable_id IS NOT NULL)
    )
);

CREATE INDEX idx_write_offs_receivable ON write_offs(receivable_id);
