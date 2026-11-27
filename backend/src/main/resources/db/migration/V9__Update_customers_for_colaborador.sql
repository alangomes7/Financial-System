-- Preserve the existing customer rows while replacing their API-facing fields.
ALTER TABLE customers RENAME COLUMN name TO colaborador;
ALTER TABLE customers RENAME COLUMN document TO legacy_document;
ALTER TABLE customers RENAME COLUMN phone TO legacy_phone;
ALTER TABLE customers RENAME COLUMN email TO legacy_email;
ALTER TABLE customers RENAME COLUMN whatsapp TO legacy_whatsapp;
ALTER TABLE customers RENAME COLUMN billing_address TO legacy_billing_address;
ALTER TABLE customers RENAME COLUMN notes TO legacy_notes;

ALTER TABLE customers
    ADD COLUMN numero_contato VARCHAR(30),
    ADD COLUMN cpf VARCHAR(11) UNIQUE,
    ADD COLUMN email_google_drive VARCHAR(255),
    ADD COLUMN rg VARCHAR(30),
    ADD COLUMN cep VARCHAR(9),
    ADD COLUMN rua VARCHAR(255),
    ADD COLUMN numero_endereco VARCHAR(30),
    ADD COLUMN complemento VARCHAR(255),
    ADD COLUMN bairro VARCHAR(120),
    ADD COLUMN cidade VARCHAR(120),
    ADD COLUMN uf VARCHAR(2),
    ADD COLUMN ctf VARCHAR(50),
    ADD COLUMN criatorio UUID;

ALTER INDEX idx_customers_document RENAME TO idx_customers_legacy_document;
