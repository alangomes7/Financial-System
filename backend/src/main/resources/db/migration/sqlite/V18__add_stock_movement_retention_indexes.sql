-- =============================================================================
-- V18 (SQLite / desktop): Optimize stock movement retention cleanup and
-- 24-month reporting queries. Mirrors PostgreSQL V31.
-- =============================================================================

CREATE INDEX IF NOT EXISTS idx_stock_movements_company_reservation_created
    ON stock_movements (company_id, created_at)
    WHERE reservation_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_stock_movements_company_type_created
    ON stock_movements (company_id, movement_type, created_at DESC);
