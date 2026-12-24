-- =============================================================================
-- V24: Extended Company Profile fields and customizable PDF header/footer design
-- =============================================================================

ALTER TABLE companies
    ADD COLUMN legal_name             VARCHAR(150),
    ADD COLUMN whatsapp               VARCHAR(20),
    ADD COLUMN website                VARCHAR(255),
    ADD COLUMN additional_information TEXT;

CREATE TABLE company_pdf_settings (
    id                 UUID         PRIMARY KEY,
    company_id         UUID         NOT NULL,
    page_size          VARCHAR(20)  NOT NULL DEFAULT 'A4',
    page_orientation   VARCHAR(20)  NOT NULL DEFAULT 'PORTRAIT',
    header_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    header_design_json TEXT,
    footer_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    footer_design_json TEXT,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_company_pdf_settings_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT uq_company_pdf_settings_company
        UNIQUE (company_id),
    CONSTRAINT ck_company_pdf_settings_page_size
        CHECK (page_size IN ('A4', 'LETTER', 'LEGAL')),
    CONSTRAINT ck_company_pdf_settings_orientation
        CHECK (page_orientation IN ('PORTRAIT', 'LANDSCAPE'))
);
