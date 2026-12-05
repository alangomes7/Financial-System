DROP INDEX IF EXISTS uq_products_code_ci;
DROP INDEX IF EXISTS uq_products_company_code_ci;
DROP INDEX IF EXISTS idx_products_code;
DROP INDEX IF EXISTS idx_products_description;
DROP INDEX IF EXISTS idx_products_kind_active;
DROP INDEX IF EXISTS idx_products_company_kind_active;

ALTER TABLE products DROP CONSTRAINT IF EXISTS chk_products_kind_fields;
ALTER TABLE products DROP CONSTRAINT IF EXISTS chk_products_quantity_nonnegative;
ALTER TABLE products DROP COLUMN kind;
ALTER TABLE products DROP COLUMN code;
ALTER TABLE products DROP COLUMN ncm;
ALTER TABLE products DROP COLUMN cst_csosn;
ALTER TABLE products DROP COLUMN cfop;
ALTER TABLE products DROP COLUMN unit;
ALTER TABLE products DROP COLUMN total_price;
ALTER TABLE products DROP COLUMN discount;
ALTER TABLE products DROP COLUMN icms_base;
ALTER TABLE products DROP COLUMN icms_value;
ALTER TABLE products DROP COLUMN ipi_value;
ALTER TABLE products DROP COLUMN issqn_base;
ALTER TABLE products DROP COLUMN issqn_value;

ALTER TABLE products RENAME COLUMN description TO name;
ALTER TABLE products RENAME COLUMN quantity_on_hand TO quantity;
ALTER TABLE products RENAME COLUMN unit_price TO price;
UPDATE products SET name = 'Unnamed product' WHERE name IS NULL OR BTRIM(name) = '';
UPDATE products SET quantity = 0 WHERE quantity IS NULL;
UPDATE products SET price = 0 WHERE price IS NULL;
ALTER TABLE products ALTER COLUMN name SET NOT NULL;
ALTER TABLE products ALTER COLUMN quantity SET NOT NULL;
ALTER TABLE products ALTER COLUMN quantity SET DEFAULT 0;
ALTER TABLE products ALTER COLUMN price SET NOT NULL;
ALTER TABLE products ADD CONSTRAINT chk_products_quantity_nonnegative CHECK (quantity >= 0);

CREATE INDEX idx_products_name ON products(name);
