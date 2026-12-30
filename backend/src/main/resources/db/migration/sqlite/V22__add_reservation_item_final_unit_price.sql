ALTER TABLE reservation_items
    ADD COLUMN final_unit_price NUMERIC(12, 2) NOT NULL DEFAULT 0
        CHECK (final_unit_price >= 0);

UPDATE reservation_items
SET final_unit_price = MAX(
    0,
    ROUND(
        CASE
            WHEN (
                SELECT COUNT(*)
                FROM reservation_items ri2
                WHERE ri2.company_id = reservation_items.company_id
                  AND ri2.reservation_id = reservation_items.reservation_id
            ) = 1 AND reservation_items.quantity > 0
            THEN (
                SELECT CAST(r.total_amount AS REAL)
                FROM reservations r
                WHERE r.company_id = reservation_items.company_id
                  AND r.id = reservation_items.reservation_id
            ) / reservation_items.quantity
            WHEN (
                SELECT COALESCE(SUM(CAST(ri2.unit_price AS REAL) * ri2.quantity), 0)
                FROM reservation_items ri2
                WHERE ri2.company_id = reservation_items.company_id
                  AND ri2.reservation_id = reservation_items.reservation_id
            ) > 0
            THEN CAST(reservation_items.unit_price AS REAL) * (
                (
                    SELECT CAST(r.total_amount AS REAL)
                    FROM reservations r
                    WHERE r.company_id = reservation_items.company_id
                      AND r.id = reservation_items.reservation_id
                ) / (
                    SELECT SUM(CAST(ri2.unit_price AS REAL) * ri2.quantity)
                    FROM reservation_items ri2
                    WHERE ri2.company_id = reservation_items.company_id
                      AND ri2.reservation_id = reservation_items.reservation_id
                )
            )
            WHEN (
                SELECT COALESCE(SUM(ri2.quantity), 0)
                FROM reservation_items ri2
                WHERE ri2.company_id = reservation_items.company_id
                  AND ri2.reservation_id = reservation_items.reservation_id
            ) > 0
            THEN (
                SELECT CAST(r.total_amount AS REAL)
                FROM reservations r
                WHERE r.company_id = reservation_items.company_id
                  AND r.id = reservation_items.reservation_id
            ) / (
                SELECT SUM(ri2.quantity)
                FROM reservation_items ri2
                WHERE ri2.company_id = reservation_items.company_id
                  AND ri2.reservation_id = reservation_items.reservation_id
            )
            ELSE CAST(reservation_items.unit_price AS REAL)
        END,
        2
    )
);
