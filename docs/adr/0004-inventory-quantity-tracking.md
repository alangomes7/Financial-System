# ADR 0004: Track inventory quantities in the MVP

- Status: Accepted (Amended by `V27__Simplify_products.sql`: `products` was simplified to `name`, `quantity`, `price`, `active`; `quantity` tracking and backend `inventory_movements` endpoints remain, while the `/products` UI exposes the simplified 3-field CRUD only)
- Date: 2026-11-09

## Context

The MVP requires quantity tracking for physical products, while
services do not consume inventory quantities. Stock history must be
explainable rather than represented only by a mutable current balance.

## Decision

Track on-hand and minimum quantities for inventory-enabled physical
products. Persist inventory movement records for quantity changes and
maintain a current on-hand balance that reconciles to those movements.
Sales and their stock movements must be committed atomically.
Inventory valuation and advanced stock costing are outside the MVP.

## Consequences

- Product/service records need a way to distinguish physical goods from
  services and to enable quantity tracking.
- Inventory adjustments and sale movements must retain their reason,
  timestamp, actor, and source record for auditability.
- The policy for allowing sales that exceed available stock and whether
  refunds restore stock remains open and must be decided before the
  related behavior is implemented.

