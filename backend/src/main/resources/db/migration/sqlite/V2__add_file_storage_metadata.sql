ALTER TABLE customers ADD COLUMN photo_storage_key VARCHAR(500);
ALTER TABLE customers ADD COLUMN photo_content_type VARCHAR(100);

CREATE INDEX idx_customers_photo_storage_key
    ON customers (photo_storage_key)
    WHERE photo_storage_key IS NOT NULL;

ALTER TABLE reminder_attachments ADD COLUMN storage_key VARCHAR(500);

CREATE INDEX idx_reminder_attachments_storage_key
    ON reminder_attachments (storage_key)
    WHERE storage_key IS NOT NULL;
