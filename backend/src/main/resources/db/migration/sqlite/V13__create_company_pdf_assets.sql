-- =============================================================================
-- V13 (SQLite / desktop): Company logo dimensions and tenant-scoped PDF design
-- image assets. Mirrors PostgreSQL V25.
-- =============================================================================

ALTER TABLE company_settings ADD COLUMN logo_width_pt REAL;
ALTER TABLE company_settings ADD COLUMN logo_height_pt REAL;

CREATE TABLE company_pdf_assets (
    id           VARCHAR(36)  PRIMARY KEY,
    company_id   VARCHAR(36)  NOT NULL,
    file_name    VARCHAR(255) NOT NULL,
    storage_key  VARCHAR(500) NOT NULL UNIQUE,
    content_type VARCHAR(100) NOT NULL,
    file_size    BIGINT       NOT NULL,
    width_px     INTEGER,
    height_px    INTEGER,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_company_pdf_assets_company
        FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT ck_company_pdf_assets_file_size
        CHECK (file_size > 0)
);

CREATE INDEX idx_company_pdf_assets_company_id
    ON company_pdf_assets (company_id);
