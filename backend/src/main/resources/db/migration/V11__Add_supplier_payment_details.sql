ALTER TABLE suppliers
    ADD COLUMN bank_name VARCHAR(120),
    ADD COLUMN bank_branch VARCHAR(30),
    ADD COLUMN bank_account VARCHAR(50),
    ADD COLUMN pix_key VARCHAR(255),
    ADD COLUMN preferred_payment_method VARCHAR(30),
    ADD COLUMN default_payment_term_days INTEGER;

ALTER TABLE suppliers
    ADD CONSTRAINT chk_suppliers_payment_method
        CHECK (
            preferred_payment_method IS NULL
            OR preferred_payment_method IN ('PIX', 'BANK_TRANSFER', 'BOLETO', 'CASH', 'OTHER')
        ),
    ADD CONSTRAINT chk_suppliers_payment_term_days
        CHECK (
            default_payment_term_days IS NULL
            OR default_payment_term_days BETWEEN 0 AND 365
        );
