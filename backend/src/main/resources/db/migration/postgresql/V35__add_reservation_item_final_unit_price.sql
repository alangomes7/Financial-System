ALTER TABLE reservation_items
    ADD COLUMN final_unit_price NUMERIC(12, 2) NOT NULL DEFAULT 0;

WITH totals AS (
    SELECT
        ri.company_id,
        ri.reservation_id,
        COUNT(*) AS item_count,
        COALESCE(SUM(ri.unit_price * ri.quantity), 0) AS catalog_total,
        COALESCE(SUM(ri.quantity), 0) AS total_qty
    FROM reservation_items ri
    GROUP BY ri.company_id, ri.reservation_id
)
UPDATE reservation_items ri
SET final_unit_price = GREATEST(
    0.00,
    ROUND(
        CASE
            WHEN t.item_count = 1 AND ri.quantity > 0
                THEN r.total_amount / ri.quantity
            WHEN t.catalog_total > 0
                THEN ri.unit_price * (r.total_amount / t.catalog_total)
            WHEN t.total_qty > 0
                THEN r.total_amount / t.total_qty
            ELSE ri.unit_price
        END,
        2
    )
)
FROM reservations r, totals t
WHERE r.company_id = ri.company_id
  AND r.id = ri.reservation_id
  AND t.company_id = ri.company_id
  AND t.reservation_id = ri.reservation_id;

ALTER TABLE reservation_items
    ADD CONSTRAINT ck_reservation_items_final_unit_price_non_negative
    CHECK (final_unit_price >= 0);
