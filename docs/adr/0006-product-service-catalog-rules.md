# ADR 0006: Product and service catalog rules

## Status

Accepted

## Decisions

- Products and services share one catalog table and are distinguished by
  `kind` (`PRODUCT` or `SERVICE`).
- `description`, optional `code`, optional `unit`, optional price fields, and
  `active` are the common catalog fields.
- Codes/SKUs are optional but case-insensitively unique per company across all
  that company's catalog records (`uq_products_company_code_ci` on
  `(company_id, LOWER(code))`), including deactivated records. This prevents
  historical records within a tenant from becoming ambiguous when an item is
  reactivated or referenced by a sale, while allowing independent companies to
  share SKUs.
- Units are limited to `UN`, `KG`, `G`, `L`, `ML`, `M`, `CM`, `HR`, `HOUR`, `DAY`,
  `MONTH`, `SERV`, `KIT`, `BOX`, and `PACK`, and are stored uppercase.
- Tax fields are optional catalog metadata: product tax fields are limited to
  products and ISSQN fields are limited to services. Tax calculation is out of
  scope for this catalog slice.
- Inventory is separate from catalog data. Only physical products have stock;
  stock changes are recorded as inventory movements.
