-- =============================================================================
-- V25: Company logo dimensions and tenant-scoped PDF design image assets
-- =============================================================================

ALTER TABLE company_settings
    ADD COLUMN logo_width_pt  DOUBLE PRECISION,
    ADD COLUMN logo_height_pt DOUBLE PRECISION;

CREATE TABLE company_pdf_assets (
    id           UUID         PRIMARY KEY,
    company_id   UUID         NOT NULL,
    file_name    VARCHAR(255) NOT NULL,
    storage_key  VARCHAR(500) NOT NULL UNIQUE,
    content_type VARCHAR(100) NOT NULL,
    file_size    BIGINT       NOT NULL,
    width_px     INTEGER,
    height_px    INTEGER,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_company_pdf_assets_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT ck_company_pdf_assets_file_size
        CHECK (file_size > 0)
);

CREATE INDEX idx_company_pdf_assets_company_id
    ON company_pdf_assets (company_id);
