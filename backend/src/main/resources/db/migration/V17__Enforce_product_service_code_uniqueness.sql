-- A code/SKU identifies one catalog item, including historical inactive items.
-- NULL remains allowed for items without a business code.
CREATE UNIQUE INDEX uq_products_code_ci
    ON products (LOWER(code))
    WHERE code IS NOT NULL;
