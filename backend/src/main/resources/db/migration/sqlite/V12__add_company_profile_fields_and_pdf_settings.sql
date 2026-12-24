-- =============================================================================
-- V12 (SQLite / desktop): Extended Company Profile fields and customizable PDF
-- header/footer design. Mirrors PostgreSQL V24.
-- =============================================================================

ALTER TABLE companies ADD COLUMN legal_name VARCHAR(150);
ALTER TABLE companies ADD COLUMN whatsapp VARCHAR(20);
ALTER TABLE companies ADD COLUMN website VARCHAR(255);
ALTER TABLE companies ADD COLUMN additional_information TEXT;

CREATE TABLE company_pdf_settings (
    id                 VARCHAR(36)  PRIMARY KEY,
    company_id         VARCHAR(36)  NOT NULL,
    page_size          VARCHAR(20)  NOT NULL DEFAULT 'A4',
    page_orientation   VARCHAR(20)  NOT NULL DEFAULT 'PORTRAIT',
    header_enabled     BOOLEAN      NOT NULL DEFAULT 1,
    header_design_json TEXT,
    footer_enabled     BOOLEAN      NOT NULL DEFAULT 1,
    footer_design_json TEXT,
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_company_pdf_settings_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT uq_company_pdf_settings_company
        UNIQUE (company_id),
    CONSTRAINT ck_company_pdf_settings_page_size
        CHECK (page_size IN ('A4', 'LETTER', 'LEGAL')),
    CONSTRAINT ck_company_pdf_settings_orientation
        CHECK (page_orientation IN ('PORTRAIT', 'LANDSCAPE'))
);
