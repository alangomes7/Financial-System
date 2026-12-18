ALTER TABLE sales
    ADD COLUMN payment_day INTEGER NULL;

ALTER TABLE sales
    ADD CONSTRAINT ck_sales_payment_day
        CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 28));
