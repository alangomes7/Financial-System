# ADR 0001: Use a modular monolith

- Status: Accepted (Single-company context superseded by [ADR 0007](0007-two-account-model-and-tenant-isolation.md))
- Date: 2026-11-09

## Context

The initial product serves one company and is being built by a small team.
The business domains have clear boundaries, but no current need for
independent service deployment or scaling.

## Decision

Build one deployable Spring Boot backend as a modular monolith, with
feature-oriented packages and explicit service boundaries. Keep the
Next.js frontend as a separate application. Do not introduce
microservices for the MVP.

## Consequences

- A feature can be developed and deployed without distributed service
  infrastructure.
- Modules must not reach into other modules' repositories; cross-module
  operations use explicit service interfaces.
- Module boundaries must remain clear so a future extraction is possible
  if a demonstrated need arises.
- The package layout follows the existing `br.com.financial` root.

