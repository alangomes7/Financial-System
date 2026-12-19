ALTER TABLE company_settings
  ADD COLUMN logo_storage_key VARCHAR(500);

ALTER TABLE company_settings
  ADD COLUMN logo_content_type VARCHAR(100);

ALTER TABLE company_settings
  ADD COLUMN brand_primary_color VARCHAR(7)
  CHECK (brand_primary_color IS NULL OR (length(brand_primary_color) = 7 AND substr(brand_primary_color, 1, 1) = '#'));

ALTER TABLE company_settings
  ADD COLUMN brand_secondary_color VARCHAR(7)
  CHECK (brand_secondary_color IS NULL OR (length(brand_secondary_color) = 7 AND substr(brand_secondary_color, 1, 1) = '#'));

ALTER TABLE company_settings
  ADD COLUMN brand_accent_color VARCHAR(7)
  CHECK (brand_accent_color IS NULL OR (length(brand_accent_color) = 7 AND substr(brand_accent_color, 1, 1) = '#'));
