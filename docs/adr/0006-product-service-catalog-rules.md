# ADR 0006: Product and service catalog rules

## Status

Superseded in part by `V27__Simplify_products.sql` (which dropped `kind`, `code`, `ncm`, `cst_csosn`, `cfop`, `unit`, `total_price`, `discount`, `icms_*`, `ipi_value`, `issqn_*`, and `uq_products_company_code_ci` from `products`, renaming `description` → `name`, `quantity_on_hand` → `quantity`, and `unit_price` → `price`; `ProductKind` and `ProductUnit` remain in use on `invoice_line_items` and `sale_items`).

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
