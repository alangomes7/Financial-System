ALTER TABLE sales
    ADD COLUMN payment_day INTEGER NULL CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 28));
