# ADR 0003: Model receipts and disbursements as payment events

- Status: Accepted
- Date: 2026-11-09

## Context

The system must distinguish obligations from actual money movement,
support partial settlement, and report both receipts and disbursements.
Refunds and reversals must preserve the original financial history.

## Decision

Use a shared payment event with a required direction (`receipt` or
`disbursement`). Connect it to obligations through payment allocations.
Each allocation must reference exactly one receivable or payable, using
separate nullable foreign keys and a database check constraint. A
refund is a separate payment event with an `is_refund` indicator and,
when known, a link to the original payment. A posted payment is
immutable; a requested reversal is represented by a linked compensating
event and audited.

## Consequences

- Receipts and disbursements share core payment data but remain
  distinguishable by direction.
- Partial payments and one payment allocated across obligations are
  supported without changing the original obligation.
- Allocations require atomic validation against both the payment amount
  and each obligation's remaining balance.
- Payment posting and reversal must be idempotent and transactional.
- Unallocated credits, overpayments, and refunds beyond an original
  payment need a separately approved workflow; they are not implicit
  allocation behavior.

