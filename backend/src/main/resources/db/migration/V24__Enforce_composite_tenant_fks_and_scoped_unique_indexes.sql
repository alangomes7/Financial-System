-- V24__Enforce_composite_tenant_fks_and_scoped_unique_indexes.sql
-- Enforce tenant isolation at the relational layer via composite foreign keys
-- and scope uniqueness constraints/indexes per company_id.

ALTER TABLE customers ADD CONSTRAINT uq_customers_company_id_id UNIQUE (company_id, id);
ALTER TABLE suppliers ADD CONSTRAINT uq_suppliers_company_id_id UNIQUE (company_id, id);
ALTER TABLE products ADD CONSTRAINT uq_products_company_id_id UNIQUE (company_id, id);
ALTER TABLE sales ADD CONSTRAINT uq_sales_company_id_id UNIQUE (company_id, id);
ALTER TABLE accounts_receivable ADD CONSTRAINT uq_accounts_receivable_company_id_id UNIQUE (company_id, id);
ALTER TABLE expense_categories ADD CONSTRAINT uq_expense_categories_company_id_id UNIQUE (company_id, id);
ALTER TABLE expenses ADD CONSTRAINT uq_expenses_company_id_id UNIQUE (company_id, id);
ALTER TABLE accounts_payable ADD CONSTRAINT uq_accounts_payable_company_id_id UNIQUE (company_id, id);
ALTER TABLE cash_accounts ADD CONSTRAINT uq_cash_accounts_company_id_id UNIQUE (company_id, id);
ALTER TABLE payments ADD CONSTRAINT uq_payments_company_id_id UNIQUE (company_id, id);
ALTER TABLE negotiations ADD CONSTRAINT uq_negotiations_company_id_id UNIQUE (company_id, id);
ALTER TABLE reminder_rules ADD CONSTRAINT uq_reminder_rules_company_id_id UNIQUE (company_id, id);
ALTER TABLE reminders ADD CONSTRAINT uq_reminders_company_id_id UNIQUE (company_id, id);
ALTER TABLE payroll_recipients ADD CONSTRAINT uq_payroll_recipients_company_id_id UNIQUE (company_id, id);
ALTER TABLE payroll_periods ADD CONSTRAINT uq_payroll_periods_company_id_id UNIQUE (company_id, id);

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_company_product
        FOREIGN KEY (company_id, product_id) REFERENCES products(company_id, id);

ALTER TABLE invoice_line_items
    ADD CONSTRAINT fk_invoice_line_items_company_product
        FOREIGN KEY (company_id, product_id) REFERENCES products(company_id, id);

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_company_customer
        FOREIGN KEY (company_id, customer_id) REFERENCES customers(company_id, id);

ALTER TABLE sale_items
    ADD CONSTRAINT fk_sale_items_company_sale
        FOREIGN KEY (company_id, sale_id) REFERENCES sales(company_id, id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_sale_items_company_product
        FOREIGN KEY (company_id, product_id) REFERENCES products(company_id, id);

ALTER TABLE sale_installment_schedules
    ADD CONSTRAINT fk_sale_installment_schedules_company_sale
        FOREIGN KEY (company_id, sale_id) REFERENCES sales(company_id, id) ON DELETE CASCADE;

ALTER TABLE accounts_receivable
    ADD CONSTRAINT fk_accounts_receivable_company_sale
        FOREIGN KEY (company_id, sale_id) REFERENCES sales(company_id, id),
    ADD CONSTRAINT fk_accounts_receivable_company_customer
        FOREIGN KEY (company_id, customer_id) REFERENCES customers(company_id, id);

ALTER TABLE expenses
    ADD CONSTRAINT fk_expenses_company_category
        FOREIGN KEY (company_id, category_id) REFERENCES expense_categories(company_id, id),
    ADD CONSTRAINT fk_expenses_company_supplier
        FOREIGN KEY (company_id, supplier_id) REFERENCES suppliers(company_id, id);

ALTER TABLE accounts_payable
    ADD CONSTRAINT fk_accounts_payable_company_expense
        FOREIGN KEY (company_id, expense_id) REFERENCES expenses(company_id, id),
    ADD CONSTRAINT fk_accounts_payable_company_supplier
        FOREIGN KEY (company_id, supplier_id) REFERENCES suppliers(company_id, id);

ALTER TABLE expense_attachments
    ADD CONSTRAINT fk_expense_attachments_company_expense
        FOREIGN KEY (company_id, expense_id) REFERENCES expenses(company_id, id);

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_company_cash_account
        FOREIGN KEY (company_id, cash_account_id) REFERENCES cash_accounts(company_id, id),
    ADD CONSTRAINT fk_payments_company_reverses_payment
        FOREIGN KEY (company_id, reverses_payment_id) REFERENCES payments(company_id, id);

ALTER TABLE payment_allocations
    ADD CONSTRAINT fk_payment_allocations_company_payment
        FOREIGN KEY (company_id, payment_id) REFERENCES payments(company_id, id),
    ADD CONSTRAINT fk_payment_allocations_company_receivable
        FOREIGN KEY (company_id, receivable_id) REFERENCES accounts_receivable(company_id, id),
    ADD CONSTRAINT fk_payment_allocations_company_payable
        FOREIGN KEY (company_id, payable_id) REFERENCES accounts_payable(company_id, id);

ALTER TABLE write_offs
    ADD CONSTRAINT fk_write_offs_company_receivable
        FOREIGN KEY (company_id, receivable_id) REFERENCES accounts_receivable(company_id, id),
    ADD CONSTRAINT fk_write_offs_company_payable
        FOREIGN KEY (company_id, payable_id) REFERENCES accounts_payable(company_id, id);

ALTER TABLE negotiations
    ADD CONSTRAINT fk_negotiations_company_customer
        FOREIGN KEY (company_id, customer_id) REFERENCES customers(company_id, id),
    ADD CONSTRAINT fk_negotiations_company_receivable
        FOREIGN KEY (company_id, receivable_id) REFERENCES accounts_receivable(company_id, id);

ALTER TABLE negotiation_interactions
    ADD CONSTRAINT fk_negotiation_interactions_company_negotiation
        FOREIGN KEY (company_id, negotiation_id) REFERENCES negotiations(company_id, id) ON DELETE CASCADE;

ALTER TABLE negotiation_attachments
    ADD CONSTRAINT fk_negotiation_attachments_company_negotiation
        FOREIGN KEY (company_id, negotiation_id) REFERENCES negotiations(company_id, id) ON DELETE CASCADE;

ALTER TABLE notification_preferences
    ADD CONSTRAINT fk_notification_preferences_company_customer
        FOREIGN KEY (company_id, customer_id) REFERENCES customers(company_id, id);

ALTER TABLE reminders
    ADD CONSTRAINT fk_reminders_company_receivable
        FOREIGN KEY (company_id, receivable_id) REFERENCES accounts_receivable(company_id, id),
    ADD CONSTRAINT fk_reminders_company_rule
        FOREIGN KEY (company_id, rule_id) REFERENCES reminder_rules(company_id, id);

ALTER TABLE reminder_delivery_attempts
    ADD CONSTRAINT fk_reminder_delivery_attempts_company_reminder
        FOREIGN KEY (company_id, reminder_id) REFERENCES reminders(company_id, id) ON DELETE CASCADE;

ALTER TABLE payroll_periods
    ADD CONSTRAINT fk_payroll_periods_company_recipient
        FOREIGN KEY (company_id, recipient_id) REFERENCES payroll_recipients(company_id, id);

ALTER TABLE payroll_statement_history
    ADD CONSTRAINT fk_payroll_statement_history_company_period
        FOREIGN KEY (company_id, period_id) REFERENCES payroll_periods(company_id, id);

-- Scope unique constraints & indexes per company_id
ALTER TABLE customers
    DROP CONSTRAINT IF EXISTS customers_document_key,
    DROP CONSTRAINT IF EXISTS customers_legacy_document_key,
    DROP CONSTRAINT IF EXISTS customers_cpf_key;
CREATE UNIQUE INDEX uq_customers_company_cpf
    ON customers (company_id, cpf) WHERE cpf IS NOT NULL;
CREATE UNIQUE INDEX uq_customers_company_legacy_document
    ON customers (company_id, legacy_document) WHERE legacy_document IS NOT NULL;

ALTER TABLE suppliers
    DROP CONSTRAINT IF EXISTS suppliers_tax_document_key;
CREATE UNIQUE INDEX uq_suppliers_company_tax_document
    ON suppliers (company_id, tax_document) WHERE tax_document IS NOT NULL;

DROP INDEX IF EXISTS uq_products_code_ci;
CREATE UNIQUE INDEX uq_products_company_code_ci
    ON products (company_id, LOWER(code)) WHERE code IS NOT NULL;

DROP INDEX IF EXISTS uq_expense_categories_name_lower;
CREATE UNIQUE INDEX uq_expense_categories_company_name_lower
    ON expense_categories (company_id, LOWER(name));

DROP INDEX IF EXISTS uq_cash_accounts_name_lower;
CREATE UNIQUE INDEX uq_cash_accounts_company_name_lower
    ON cash_accounts (company_id, LOWER(name));

DROP INDEX IF EXISTS uq_payments_idempotency_key;
CREATE UNIQUE INDEX uq_payments_company_idempotency_key
    ON payments (company_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

ALTER TABLE notification_preferences
    DROP CONSTRAINT IF EXISTS notification_preferences_customer_id_key;
CREATE UNIQUE INDEX uq_notification_preferences_company_customer
    ON notification_preferences (company_id, customer_id);

ALTER TABLE reminder_rules
    DROP CONSTRAINT IF EXISTS uq_reminder_rules_cycle;
CREATE UNIQUE INDEX uq_reminder_rules_company_cycle
    ON reminder_rules (company_id, day_offset, event_type, channel);

ALTER TABLE reminders
    DROP CONSTRAINT IF EXISTS reminders_deduplication_key_key;
CREATE UNIQUE INDEX uq_reminders_company_deduplication_key
    ON reminders (company_id, deduplication_key);

ALTER TABLE birds
    DROP CONSTRAINT IF EXISTS birds_band_number_key;
CREATE UNIQUE INDEX uq_birds_company_band_number
    ON birds (company_id, band_number);

-- Tenant-leading query indexes
CREATE INDEX idx_customers_company_active_created ON customers(company_id, is_active, created_at DESC);
CREATE INDEX idx_suppliers_company_active_created ON suppliers(company_id, is_active, created_at DESC);
CREATE INDEX idx_products_company_kind_active ON products(company_id, kind, is_active);
CREATE INDEX idx_sales_company_status_date ON sales(company_id, status, sale_date DESC);
CREATE INDEX idx_accounts_receivable_company_status_due ON accounts_receivable(company_id, status, due_date ASC);
CREATE INDEX idx_expenses_company_status_issue ON expenses(company_id, status, issue_date DESC);
CREATE INDEX idx_accounts_payable_company_status_due ON accounts_payable(company_id, status, due_date ASC);
CREATE INDEX idx_payments_company_direction_status_date ON payments(company_id, direction, status, payment_date DESC);
CREATE INDEX idx_negotiations_company_status_follow_up ON negotiations(company_id, status, next_follow_up_date);
CREATE INDEX idx_reminders_company_status_next_attempt ON reminders(company_id, status, next_attempt_at, scheduled_at);
CREATE INDEX idx_payroll_periods_company_dates ON payroll_periods(company_id, period_start, period_end);
CREATE INDEX idx_birds_company_status ON birds(company_id, status);
