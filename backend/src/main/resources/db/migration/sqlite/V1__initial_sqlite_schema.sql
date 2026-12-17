CREATE TABLE system_admins (
    id            VARCHAR(36)  PRIMARY KEY,
    name          VARCHAR(150) NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT 1,
    last_login_at TIMESTAMP,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_system_admins_email UNIQUE (email)
);

CREATE UNIQUE INDEX uq_system_admins_email_lower
    ON system_admins (LOWER(email));

CREATE TABLE companies (
    id             VARCHAR(36)  PRIMARY KEY,
    tax_identifier VARCHAR(14)  NOT NULL,
    name           VARCHAR(150) NOT NULL,
    email          VARCHAR(150) NOT NULL,
    phone          VARCHAR(20),
    postal_code    VARCHAR(8),
    street         VARCHAR(150),
    number         VARCHAR(20),
    complement     VARCHAR(100),
    neighborhood   VARCHAR(100),
    city           VARCHAR(100),
    state          VARCHAR(2),
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_companies_tax_identifier UNIQUE (tax_identifier),
    CONSTRAINT ck_companies_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_companies_tax_identifier_length CHECK (length(tax_identifier) IN (11, 14)),
    CONSTRAINT ck_companies_state_length CHECK (state IS NULL OR length(state) = 2)
);

CREATE INDEX idx_companies_status ON companies (status);
CREATE INDEX idx_companies_name ON companies (name);

CREATE TABLE company_accounts (
    id            VARCHAR(36)  PRIMARY KEY,
    company_id    VARCHAR(36)  NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT 1,
    last_login_at TIMESTAMP,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_company_accounts_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_company_accounts_company_id UNIQUE (company_id),
    CONSTRAINT uq_company_accounts_email UNIQUE (email),
    CONSTRAINT uq_company_accounts_company_and_id UNIQUE (company_id, id)
);

CREATE UNIQUE INDEX uq_company_accounts_email_lower
    ON company_accounts (LOWER(email));

CREATE INDEX idx_company_accounts_company_id
    ON company_accounts (company_id);

CREATE TABLE customers (
    id           VARCHAR(36)  PRIMARY KEY,
    company_id   VARCHAR(36)  NOT NULL,
    cpf          VARCHAR(11)  NOT NULL,
    name         VARCHAR(150) NOT NULL,
    photo        VARCHAR(500),
    whatsapp     VARCHAR(20),
    postal_code  VARCHAR(8),
    street       VARCHAR(150),
    number       VARCHAR(20),
    complement   VARCHAR(100),
    neighborhood VARCHAR(100),
    city         VARCHAR(100),
    state        VARCHAR(2),
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at   TIMESTAMP,

    CONSTRAINT fk_customers_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_customers_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_customers_cpf_length
        CHECK (length(cpf) = 11),
    CONSTRAINT ck_customers_postal_code_length
        CHECK (postal_code IS NULL OR length(postal_code) = 8),
    CONSTRAINT ck_customers_state_length
        CHECK (state IS NULL OR length(state) = 2)
);

CREATE UNIQUE INDEX uq_customers_company_cpf_active
    ON customers (company_id, cpf)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_customers_company_id
    ON customers (company_id);

CREATE INDEX idx_customers_company_name
    ON customers (company_id, name)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_customers_company_cpf
    ON customers (company_id, cpf);

CREATE TABLE products (
    id         VARCHAR(36)    PRIMARY KEY,
    company_id VARCHAR(36)    NOT NULL,
    name       VARCHAR(150)   NOT NULL,
    quantity   INTEGER        NOT NULL DEFAULT 0,
    price      NUMERIC(12, 2) NOT NULL,
    created_at TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP,

    CONSTRAINT fk_products_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_products_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_products_quantity_non_negative
        CHECK (quantity >= 0),
    CONSTRAINT ck_products_price_non_negative
        CHECK (price >= 0)
);

CREATE INDEX idx_products_company_id
    ON products (company_id);

CREATE INDEX idx_products_company_name
    ON products (company_id, name)
    WHERE deleted_at IS NULL;

CREATE TABLE sales (
    id              VARCHAR(36)    PRIMARY KEY,
    company_id      VARCHAR(36)    NOT NULL,
    customer_id     VARCHAR(36)    NOT NULL,
    sale_date       TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total_amount    NUMERIC(12, 2) NOT NULL,
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    notes           TEXT,
    status          VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    created_at      TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cancelled_at    TIMESTAMP,

    CONSTRAINT fk_sales_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_sales_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_sales_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_sales_status
        CHECK (status IN ('DRAFT', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_sales_total_amount_non_negative
        CHECK (total_amount >= 0),
    CONSTRAINT ck_sales_discount_amount_non_negative
        CHECK (discount_amount >= 0),
    CONSTRAINT ck_sales_cancelled_at_consistency
        CHECK (
            (status = 'CANCELLED' AND cancelled_at IS NOT NULL)
            OR (status <> 'CANCELLED' AND cancelled_at IS NULL)
        )
);

CREATE INDEX idx_sales_company_id
    ON sales (company_id);

CREATE INDEX idx_sales_company_customer
    ON sales (company_id, customer_id);

CREATE INDEX idx_sales_company_status
    ON sales (company_id, status);

CREATE INDEX idx_sales_company_sale_date
    ON sales (company_id, sale_date DESC);

CREATE TABLE sale_items (
    id           VARCHAR(36)    PRIMARY KEY,
    company_id   VARCHAR(36)    NOT NULL,
    sale_id      VARCHAR(36)    NOT NULL,
    product_id   VARCHAR(36)    NOT NULL,
    product_name VARCHAR(150)   NOT NULL,
    quantity     INTEGER        NOT NULL,
    unit_price   NUMERIC(12, 2) NOT NULL,
    subtotal     NUMERIC(12, 2) NOT NULL,

    CONSTRAINT fk_sale_items_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_sale_items_sale_company
        FOREIGN KEY (company_id, sale_id) REFERENCES sales (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_sale_items_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_sale_items_quantity_positive
        CHECK (quantity > 0),
    CONSTRAINT ck_sale_items_unit_price_non_negative
        CHECK (unit_price >= 0),
    CONSTRAINT ck_sale_items_subtotal_non_negative
        CHECK (subtotal >= 0),
    CONSTRAINT ck_sale_items_subtotal_math
        CHECK (ROUND(subtotal, 2) = ROUND(quantity * unit_price, 2))
);

CREATE INDEX idx_sale_items_company_sale
    ON sale_items (company_id, sale_id);

CREATE INDEX idx_sale_items_company_product
    ON sale_items (company_id, product_id);

CREATE TABLE stock_movements (
    id                VARCHAR(36)  PRIMARY KEY,
    company_id        VARCHAR(36)  NOT NULL,
    product_id        VARCHAR(36)  NOT NULL,
    sale_id           VARCHAR(36),
    movement_type     VARCHAR(30)  NOT NULL,
    quantity_change   INTEGER      NOT NULL,
    previous_quantity INTEGER      NOT NULL,
    new_quantity      INTEGER      NOT NULL,
    reason            VARCHAR(255),
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_stock_movements_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_stock_movements_product_company
        FOREIGN KEY (company_id, product_id) REFERENCES products (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_stock_movements_sale_company
        FOREIGN KEY (company_id, sale_id) REFERENCES sales (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_stock_movements_type
        CHECK (movement_type IN ('SALE', 'PURCHASE', 'ADJUSTMENT', 'RETURN', 'CANCELLATION')),
    CONSTRAINT ck_stock_movements_quantity_change_non_zero
        CHECK (quantity_change <> 0),
    CONSTRAINT ck_stock_movements_previous_quantity_non_negative
        CHECK (previous_quantity >= 0),
    CONSTRAINT ck_stock_movements_new_quantity_non_negative
        CHECK (new_quantity >= 0),
    CONSTRAINT ck_stock_movements_quantity_math
        CHECK (previous_quantity + quantity_change = new_quantity)
);

CREATE INDEX idx_stock_movements_company_id
    ON stock_movements (company_id);

CREATE INDEX idx_stock_movements_company_product_created
    ON stock_movements (company_id, product_id, created_at DESC);

CREATE INDEX idx_stock_movements_company_created
    ON stock_movements (company_id, created_at DESC);

CREATE INDEX idx_stock_movements_sale_id
    ON stock_movements (company_id, sale_id)
    WHERE sale_id IS NOT NULL;

CREATE TABLE installments (
    id                 VARCHAR(36)    PRIMARY KEY,
    company_id         VARCHAR(36)    NOT NULL,
    sale_id            VARCHAR(36)    NOT NULL,
    installment_number INTEGER        NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    due_date           DATE           NOT NULL,
    created_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_installments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_installments_sale_company
        FOREIGN KEY (company_id, sale_id) REFERENCES sales (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_installments_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT uq_installments_sale_number
        UNIQUE (sale_id, installment_number),
    CONSTRAINT ck_installments_number_positive
        CHECK (installment_number > 0),
    CONSTRAINT ck_installments_amount_non_negative
        CHECK (amount >= 0)
);

CREATE INDEX idx_installments_company_sale_number
    ON installments (company_id, sale_id, installment_number);

CREATE INDEX idx_installments_company_due_date
    ON installments (company_id, due_date);

CREATE TABLE payments (
    id                    VARCHAR(36)    PRIMARY KEY,
    company_id            VARCHAR(36)    NOT NULL,
    installment_id        VARCHAR(36)    NOT NULL,
    amount                NUMERIC(12, 2) NOT NULL,
    payment_method        VARCHAR(30)    NOT NULL,
    payment_date          TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status                VARCHAR(20)    NOT NULL DEFAULT 'CONFIRMED',
    transaction_reference VARCHAR(150),
    notes                 TEXT,
    created_at            TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_payments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_payments_installment_company
        FOREIGN KEY (company_id, installment_id) REFERENCES installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT ck_payments_amount_positive
        CHECK (amount > 0),
    CONSTRAINT ck_payments_method
        CHECK (payment_method IN ('PIX', 'CASH', 'CREDIT_CARD', 'DEBIT_CARD', 'BANK_TRANSFER', 'OTHER')),
    CONSTRAINT ck_payments_status
        CHECK (status IN ('CONFIRMED', 'CANCELLED', 'REFUNDED'))
);

CREATE INDEX idx_payments_company_id
    ON payments (company_id);

CREATE INDEX idx_payments_company_installment
    ON payments (company_id, installment_id);

CREATE INDEX idx_payments_company_status
    ON payments (company_id, status);

CREATE INDEX idx_payments_company_payment_date
    ON payments (company_id, payment_date DESC);

CREATE TABLE company_settings (
    id                             VARCHAR(36) PRIMARY KEY,
    company_id                     VARCHAR(36) NOT NULL,
    automatic_reminders_enabled    BOOLEAN     NOT NULL DEFAULT 0,
    reminder_days_before           INTEGER     NOT NULL DEFAULT 3,
    reminder_days_after            INTEGER     NOT NULL DEFAULT 3,
    max_reminders_per_installment  INTEGER     NOT NULL DEFAULT 3,
    minimum_reminder_interval_days INTEGER     NOT NULL DEFAULT 2,
    timezone                       VARCHAR(64) NOT NULL DEFAULT 'America/Sao_Paulo',
    default_reminder_channel       VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP',
    created_at                     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_company_settings_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_company_settings_company_id
        UNIQUE (company_id),
    CONSTRAINT ck_company_settings_days_before_non_negative
        CHECK (reminder_days_before >= 0),
    CONSTRAINT ck_company_settings_days_after_non_negative
        CHECK (reminder_days_after >= 0),
    CONSTRAINT ck_company_settings_max_reminders_positive
        CHECK (max_reminders_per_installment >= 1),
    CONSTRAINT ck_company_settings_min_interval_positive
        CHECK (minimum_reminder_interval_days >= 1),
    CONSTRAINT ck_company_settings_default_reminder_channel
        CHECK (default_reminder_channel IN ('WHATSAPP', 'EXTERNAL', 'EMAIL', 'SMS'))
);

CREATE INDEX idx_company_settings_auto_enabled
    ON company_settings (automatic_reminders_enabled)
    WHERE automatic_reminders_enabled = 1;

CREATE TABLE reminders (
    id                  VARCHAR(36)  PRIMARY KEY,
    company_id          VARCHAR(36)  NOT NULL,
    customer_id         VARCHAR(36)  NOT NULL,
    installment_id      VARCHAR(36),
    channel             VARCHAR(20)  NOT NULL DEFAULT 'WHATSAPP',
    trigger_type        VARCHAR(20)  NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    message             TEXT         NOT NULL,
    scheduled_at        TIMESTAMP,
    sent_at             TIMESTAMP,
    delivered_at        TIMESTAMP,
    read_at             TIMESTAMP,
    cancelled_at        TIMESTAMP,
    external_message_id VARCHAR(150),
    error_message       TEXT,
    retry_count         INTEGER      NOT NULL DEFAULT 0,
    max_retries         INTEGER      NOT NULL DEFAULT 3,
    next_retry_at       TIMESTAMP,
    idempotency_key     VARCHAR(150),
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reminders_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminders_customer_company
        FOREIGN KEY (company_id, customer_id) REFERENCES customers (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminders_installment_company
        FOREIGN KEY (company_id, installment_id) REFERENCES installments (company_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_reminders_company_and_id
        UNIQUE (company_id, id),
    CONSTRAINT ck_reminders_channel
        CHECK (channel IN ('WHATSAPP', 'EXTERNAL', 'EMAIL', 'SMS')),
    CONSTRAINT ck_reminders_trigger_type
        CHECK (trigger_type IN ('MANUAL', 'AUTOMATIC')),
    CONSTRAINT ck_reminders_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'CANCELLED')),
    CONSTRAINT ck_reminders_retries_non_negative
        CHECK (retry_count >= 0 AND max_retries >= 0)
);

CREATE UNIQUE INDEX uq_reminders_company_idempotency_key
    ON reminders (company_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_reminders_company_status_scheduled
    ON reminders (company_id, status, scheduled_at);

CREATE INDEX idx_reminders_company_customer
    ON reminders (company_id, customer_id);

CREATE INDEX idx_reminders_company_installment
    ON reminders (company_id, installment_id)
    WHERE installment_id IS NOT NULL;

CREATE INDEX idx_reminders_dispatch_queue
    ON reminders (status, scheduled_at, next_retry_at);

CREATE TABLE reminder_attachments (
    id          VARCHAR(36)  PRIMARY KEY,
    company_id  VARCHAR(36)  NOT NULL,
    reminder_id VARCHAR(36)  NOT NULL,
    file_name   VARCHAR(255) NOT NULL,
    file_url    TEXT         NOT NULL,
    file_type   VARCHAR(100) NOT NULL,
    file_size   BIGINT       NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reminder_attachments_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminder_attachments_reminder_company
        FOREIGN KEY (company_id, reminder_id) REFERENCES reminders (company_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_reminder_attachments_file_size_positive
        CHECK (file_size > 0)
);

CREATE INDEX idx_reminder_attachments_company_reminder
    ON reminder_attachments (company_id, reminder_id);

CREATE TABLE reminder_deliveries (
    id                  VARCHAR(36)  PRIMARY KEY,
    company_id          VARCHAR(36)  NOT NULL,
    reminder_id         VARCHAR(36)  NOT NULL,
    attempt_number      INTEGER      NOT NULL,
    provider_name       VARCHAR(50)  NOT NULL,
    status              VARCHAR(20)  NOT NULL,
    external_message_id VARCHAR(150),
    provider_response   TEXT,
    error_message       TEXT,
    retryable           BOOLEAN      NOT NULL DEFAULT 0,
    attempted_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    delivered_at        TIMESTAMP,
    read_at             TIMESTAMP,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_reminder_deliveries_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reminder_deliveries_reminder_company
        FOREIGN KEY (company_id, reminder_id) REFERENCES reminders (company_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_reminder_deliveries_attempt
        UNIQUE (reminder_id, attempt_number),
    CONSTRAINT ck_reminder_deliveries_attempt_positive
        CHECK (attempt_number > 0),
    CONSTRAINT ck_reminder_deliveries_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_reminder_deliveries_company_reminder_attempt
    ON reminder_deliveries (company_id, reminder_id, attempt_number DESC);

CREATE INDEX idx_reminder_deliveries_external_message_id
    ON reminder_deliveries (external_message_id)
    WHERE external_message_id IS NOT NULL;

CREATE TABLE whatsapp_integrations (
    id                     VARCHAR(36)  PRIMARY KEY,
    company_id             VARCHAR(36)  NOT NULL,
    waba_id                VARCHAR(100) NOT NULL,
    phone_number_id        VARCHAR(100) NOT NULL,
    display_phone_number   VARCHAR(30),
    encrypted_access_token TEXT         NOT NULL,
    token_expires_at       TIMESTAMP,
    status                 VARCHAR(30)  NOT NULL DEFAULT 'CONNECTED',
    verified_at            TIMESTAMP,
    last_error             TEXT,
    created_at             TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_whatsapp_integrations_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_whatsapp_integrations_company_id
        UNIQUE (company_id),
    CONSTRAINT uq_whatsapp_integrations_phone_number_id
        UNIQUE (phone_number_id),
    CONSTRAINT ck_whatsapp_integrations_status
        CHECK (status IN ('PENDING', 'CONNECTED', 'DISCONNECTED', 'ERROR'))
);

CREATE INDEX idx_whatsapp_integrations_status
    ON whatsapp_integrations (status);

CREATE TABLE webhook_events (
    id                  VARCHAR(36)  PRIMARY KEY,
    company_id          VARCHAR(36),
    event_key           VARCHAR(200) NOT NULL,
    provider_name       VARCHAR(50)  NOT NULL DEFAULT 'WHATSAPP_CLOUD',
    event_type          VARCHAR(50)  NOT NULL,
    external_message_id VARCHAR(150),
    payload             TEXT         NOT NULL,
    processing_status   VARCHAR(20)  NOT NULL DEFAULT 'RECEIVED',
    error_message       TEXT,
    received_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at        TIMESTAMP,

    CONSTRAINT fk_webhook_events_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE RESTRICT,
    CONSTRAINT uq_webhook_events_event_key
        UNIQUE (event_key),
    CONSTRAINT ck_webhook_events_processing_status
        CHECK (processing_status IN ('RECEIVED', 'PROCESSED', 'IGNORED', 'FAILED'))
);

CREATE INDEX idx_webhook_events_company_received
    ON webhook_events (company_id, received_at DESC);

CREATE INDEX idx_webhook_events_external_message_id
    ON webhook_events (external_message_id)
    WHERE external_message_id IS NOT NULL;
