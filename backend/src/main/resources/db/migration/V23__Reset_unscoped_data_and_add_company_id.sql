-- V23__Reset_unscoped_data_and_add_company_id.sql
-- Clear unscoped development/seed rows and add mandatory company_id tenant ownership
-- to every company-owned operational table.

DELETE FROM reminder_delivery_attempts;
DELETE FROM reminders;
DELETE FROM reminder_rules;
DELETE FROM notification_preferences;
DELETE FROM negotiation_attachments;
DELETE FROM negotiation_interactions;
DELETE FROM negotiations;
DELETE FROM payroll_statement_history;
DELETE FROM payroll_periods;
DELETE FROM payroll_recipients;
DELETE FROM expense_attachments;
DELETE FROM payment_allocations;
DELETE FROM write_offs;
DELETE FROM payments;
DELETE FROM accounts_payable;
DELETE FROM expenses;
DELETE FROM expense_categories;
DELETE FROM accounts_receivable;
DELETE FROM sale_installment_schedules;
DELETE FROM sale_items;
DELETE FROM sales;
DELETE FROM cash_accounts;
DELETE FROM invoice_line_items;
DELETE FROM inventory_movements;
DELETE FROM products;
DELETE FROM suppliers;
DELETE FROM customers;
DELETE FROM birds;
DELETE FROM fiscal_issuer_settings;
DELETE FROM accounts;
DELETE FROM companies;

ALTER TABLE customers ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE suppliers ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE products ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE inventory_movements ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE invoice_line_items ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE sales ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE sale_items ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE sale_installment_schedules ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE accounts_receivable ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE expense_categories ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE expenses ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE accounts_payable ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE expense_attachments ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE cash_accounts ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE payments ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE payment_allocations ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE write_offs ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE negotiations
    ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id),
    DROP COLUMN responsible_user_id,
    ADD COLUMN responsible_name VARCHAR(255) NOT NULL;
ALTER TABLE negotiation_interactions
    ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id),
    DROP COLUMN responsible_user_id,
    ADD COLUMN responsible_name VARCHAR(255) NOT NULL;
ALTER TABLE negotiation_attachments ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE notification_preferences ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE reminder_rules ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE reminders ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE reminder_delivery_attempts ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE payroll_recipients ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE payroll_periods ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE payroll_statement_history ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
ALTER TABLE fiscal_issuer_settings
    DROP COLUMN IF EXISTS singleton_key CASCADE,
    ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id),
    ADD CONSTRAINT uq_fiscal_issuer_settings_company UNIQUE (company_id);
ALTER TABLE birds ADD COLUMN company_id UUID NOT NULL REFERENCES companies(id);
