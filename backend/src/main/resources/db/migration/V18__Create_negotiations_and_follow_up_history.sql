CREATE TABLE negotiations (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customers(id),
    receivable_id UUID REFERENCES accounts_receivable(id),
    responsible_user_id UUID NOT NULL REFERENCES users(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'AGREED', 'PROMISE_BROKEN', 'CLOSED', 'CANCELLED')),
    outcome VARCHAR(1000),
    next_follow_up_date DATE,
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_negotiations_follow_up ON negotiations(status, next_follow_up_date);
CREATE INDEX idx_negotiations_customer ON negotiations(customer_id, created_at DESC);
CREATE INDEX idx_negotiations_receivable ON negotiations(receivable_id, created_at DESC);

CREATE TABLE negotiation_interactions (
    id UUID PRIMARY KEY,
    negotiation_id UUID NOT NULL REFERENCES negotiations(id) ON DELETE CASCADE,
    occurred_at TIMESTAMPTZ NOT NULL,
    note VARCHAR(4000) NOT NULL,
    outcome VARCHAR(1000),
    responsible_user_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_negotiation_interactions_history ON negotiation_interactions(negotiation_id, occurred_at ASC, created_at ASC);

CREATE TABLE negotiation_attachments (
    id UUID PRIMARY KEY,
    negotiation_id UUID NOT NULL REFERENCES negotiations(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    storage_key VARCHAR(500) NOT NULL UNIQUE,
    uploaded_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_negotiation_attachments_negotiation ON negotiation_attachments(negotiation_id, created_at DESC);
