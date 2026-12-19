ALTER TABLE customers DROP CONSTRAINT ck_customers_cpf_length;

ALTER TABLE customers
    ALTER COLUMN cpf TYPE VARCHAR(14);

ALTER TABLE customers
    ADD COLUMN customer_type VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL',
    ADD COLUMN document_number VARCHAR(14);

UPDATE customers
SET document_number = cpf
WHERE document_number IS NULL;

ALTER TABLE customers
    ALTER COLUMN document_number SET NOT NULL;

CREATE UNIQUE INDEX uq_customers_company_document_number
    ON customers (company_id, document_number);
