# ADR 0002: Use PostgreSQL and Flyway for persistence

- Status: Accepted
- Date: 2026-11-09

## Context

The application stores related financial records that require
transactional updates, exact monetary values, and traceable schema
changes.

## Decision

Use PostgreSQL as the authoritative relational database and Flyway for
versioned schema migrations. Store monetary amounts in appropriately
sized `NUMERIC` columns and calculate them with Java `BigDecimal`.
Enforce referential and basic value integrity in the database, and
business invariants in backend services.

## Consequences

- Financial workflows can update related records atomically.
- Schema changes are reviewable and repeatable across environments.
- Precision and rounding rules must be documented before implementing
  monetary calculations.
- Applied production migrations are immutable; corrections require a new
  migration.

