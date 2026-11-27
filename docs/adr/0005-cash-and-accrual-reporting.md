# ADR 0005: Provide cash and accrual-oriented reporting views

- Status: Accepted
- Date: 2026-11-09

## Context

Users need to understand both realized cash movement and amounts
recognized independently of settlement. Combining the two bases in one
undifferentiated total would be misleading.

## Decision

Provide explicitly labeled cash-basis and accrual-oriented report views.
Cash-basis values use posted receipt and disbursement events by payment
date. Accrual-oriented views use the relevant sale or expense
recognition date and do not require payment to have occurred. These
views are operational management reports and are not a claim of
statutory or formal accounting compliance.

## Consequences

- Reports must identify the selected basis and date field.
- Payment events and sale/expense recognition dates must be persisted
  separately.
- Recognition rules for edge cases (including cancellation, reversal,
  refunds, write-offs, and period adjustments) must be documented and
  tested before those reports are treated as authoritative.
- The MVP does not calculate taxes or replace professional accounting
  guidance.

