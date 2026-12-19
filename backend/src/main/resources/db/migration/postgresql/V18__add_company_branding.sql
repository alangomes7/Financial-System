ALTER TABLE company_settings
  ADD COLUMN logo_storage_key VARCHAR(500),
  ADD COLUMN logo_content_type VARCHAR(100),
  ADD COLUMN brand_primary_color VARCHAR(7),
  ADD COLUMN brand_secondary_color VARCHAR(7),
  ADD COLUMN brand_accent_color VARCHAR(7);

ALTER TABLE company_settings
  ADD CONSTRAINT chk_company_settings_brand_primary_color
    CHECK (brand_primary_color IS NULL OR (char_length(brand_primary_color) = 7 AND brand_primary_color ~ '^#[0-9A-Fa-f]{6}$')),
  ADD CONSTRAINT chk_company_settings_brand_secondary_color
    CHECK (brand_secondary_color IS NULL OR (char_length(brand_secondary_color) = 7 AND brand_secondary_color ~ '^#[0-9A-Fa-f]{6}$')),
  ADD CONSTRAINT chk_company_settings_brand_accent_color
    CHECK (brand_accent_color IS NULL OR (char_length(brand_accent_color) = 7 AND brand_accent_color ~ '^#[0-9A-Fa-f]{6}$'));
