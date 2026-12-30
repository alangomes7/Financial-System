import assert from "node:assert/strict";
import test from "node:test";
import {
  centsToApiNumber,
  centsToDecimalString,
  decimalToCents,
  formatBrlFromCents,
  formatBrlFromDigits,
  formatBrlInputOnBlur,
  maskBrlInput,
  parseBrlToApiNumber,
  parseBrlToCents,
} from "../src/lib/currency.ts";
import { computePaymentAllocationPreview } from "../src/lib/payment-allocation.ts";

test("BRL formatting formats integers, thousands, and cents in pt-BR format", () => {
  assert.equal(formatBrlFromCents(10000), "R$ 100,00");
  assert.equal(formatBrlFromCents(100000), "R$ 1.000,00");
  assert.equal(formatBrlFromCents(1000000), "R$ 10.000,00");
  assert.equal(formatBrlFromCents(150050), "R$ 1.500,50");
  assert.equal(formatBrlFromDigits("150050"), "R$ 1.500,50");
  assert.equal(formatBrlFromDigits("10000"), "R$ 100,00");
});

test("BRL parsing avoids hundreds/thousands ambiguity and converts cleanly to API numbers", () => {
  assert.equal(parseBrlToCents("100"), 10000);
  assert.equal(parseBrlToCents("1000"), 100000);
  assert.equal(parseBrlToCents("1.000"), 100000);
  assert.equal(parseBrlToCents("10.000"), 1000000);
  assert.equal(parseBrlToCents("R$ 1.500,50"), 150050);
  assert.equal(parseBrlToCents("1500,5"), 150050);
  assert.equal(parseBrlToCents("1500,50"), 150050);
  assert.equal(parseBrlToCents(",50"), 50);
  assert.equal(parseBrlToCents(""), null);
  assert.equal(parseBrlToCents("-100"), null);

  assert.equal(parseBrlToApiNumber("R$ 1.500,50"), 1500.5);
  assert.equal(parseBrlToApiNumber("10.000"), 10000);
  assert.equal(decimalToCents(19.99), 1999);
  assert.equal(centsToApiNumber(1999), 19.99);
  assert.equal(centsToDecimalString(150050), "1500.50");
});

test("BRL live mask and blur formatter preserve comma decimals and thousands separators", () => {
  assert.equal(maskBrlInput("100"), "R$ 100");
  assert.equal(maskBrlInput("1000"), "R$ 1.000");
  assert.equal(maskBrlInput("10000"), "R$ 10.000");
  assert.equal(maskBrlInput("1500,5"), "R$ 1.500,5");
  assert.equal(maskBrlInput("1500,509"), "R$ 1.500,50");
  assert.equal(formatBrlInputOnBlur("1000"), "R$ 1.000,00");
  assert.equal(formatBrlInputOnBlur("1500,5"), "R$ 1.500,50");
});

const fourInstallments = () => [
  { id: "i1", installmentNumber: 1, dueDate: "2027-01-15", currentAmountCents: 10000, paidAmountCents: 0 },
  { id: "i2", installmentNumber: 2, dueDate: "2027-02-15", currentAmountCents: 10000, paidAmountCents: 0 },
  { id: "i3", installmentNumber: 3, dueDate: "2027-03-15", currentAmountCents: 10000, paidAmountCents: 0 },
  { id: "i4", installmentNumber: 4, dueDate: "2027-04-15", currentAmountCents: 10000, paidAmountCents: 0 },
];

test("preview handles exact payment, overpayment blocking, and fully paid sale", () => {
  const exact = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 10000,
    allocationStrategy: null,
    remainingBalanceStrategy: null,
  });
  assert.equal(exact.scenario, "EXACT");
  assert.equal(exact.canSubmit, true);
  assert.equal(exact.rows.length, 1);
  assert.equal(exact.rows[0].resultingStatus, "PAID");

  const over = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 40001,
    allocationStrategy: "PROGRESSIVE",
    remainingBalanceStrategy: null,
  });
  assert.equal(over.scenario, "EXCEEDS_TOTAL_OUTSTANDING");
  assert.equal(over.canSubmit, false);
  assert.equal(over.differenceCents, 1);

  const zero = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 0,
    allocationStrategy: null,
    remainingBalanceStrategy: null,
  });
  assert.equal(zero.scenario, "INVALID");
  assert.equal(zero.canSubmit, false);
});

test("preview handles progressive and regressive allocation requiring explicit strategy", () => {
  const missingStrategy = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 25000,
    allocationStrategy: null,
    remainingBalanceStrategy: null,
  });
  assert.equal(missingStrategy.scenario, "EXCEEDS_CURRENT_INSTALLMENT");
  assert.equal(missingStrategy.requiresAllocationStrategy, true);
  assert.equal(missingStrategy.canSubmit, false);

  const progressive = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 25000,
    allocationStrategy: "PROGRESSIVE",
    remainingBalanceStrategy: null,
  });
  assert.equal(progressive.canSubmit, true);
  assert.deepEqual(
    progressive.rows.map((r) => [r.installmentNumber, r.allocatedCents, r.resultingStatus]),
    [
      [1, 10000, "PAID"],
      [2, 10000, "PAID"],
      [3, 5000, "PARTIALLY_PAID"],
    ]
  );

  const regressive = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 25000,
    allocationStrategy: "REGRESSIVE",
    remainingBalanceStrategy: null,
  });
  assert.equal(regressive.canSubmit, true);
  assert.deepEqual(
    regressive.rows.map((r) => [r.installmentNumber, r.allocatedCents, r.resultingStatus]),
    [
      [1, 10000, "PAID"],
      [3, 5000, "PARTIALLY_PAID"],
      [4, 10000, "PAID"],
    ]
  );
});

test("preview handles partial payments with KEEP, NEXT_INSTALLMENT, and FINAL_INSTALLMENTS rounding", () => {
  const keep = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 4000,
    allocationStrategy: null,
    remainingBalanceStrategy: "KEEP_ON_INSTALLMENT",
  });
  assert.equal(keep.scenario, "PARTIAL");
  assert.equal(keep.canSubmit, true);
  assert.equal(keep.rows.length, 1);
  assert.equal(keep.rows[0].newRemainingCents, 6000);

  const next = computePaymentAllocationPreview({
    totalSaleCents: 40000,
    totalConfirmedPaidCents: 0,
    installments: fourInstallments(),
    targetInstallmentId: "i1",
    paymentAmountCents: 4000,
    allocationStrategy: null,
    remainingBalanceStrategy: "NEXT_INSTALLMENT",
  });
  assert.equal(next.rows.length, 2);
  assert.equal(next.rows[0].newAmountCents, 4000);
  assert.equal(next.rows[0].newRemainingCents, 0);
  assert.equal(next.rows[1].newAmountCents, 16000);

  const finals = computePaymentAllocationPreview({
    totalSaleCents: 45000,
    totalConfirmedPaidCents: 0,
    installments: [
      { id: "i1", installmentNumber: 1, dueDate: "2027-01-15", currentAmountCents: 15000, paidAmountCents: 0 },
      { id: "i2", installmentNumber: 2, dueDate: "2027-02-15", currentAmountCents: 10000, paidAmountCents: 0 },
      { id: "i3", installmentNumber: 3, dueDate: "2027-03-15", currentAmountCents: 10000, paidAmountCents: 0 },
      { id: "i4", installmentNumber: 4, dueDate: "2027-04-15", currentAmountCents: 10000, paidAmountCents: 0 },
    ],
    targetInstallmentId: "i1",
    paymentAmountCents: 5000,
    allocationStrategy: null,
    remainingBalanceStrategy: "FINAL_INSTALLMENTS",
  });
  assert.deepEqual(
    finals.rows.map((r) => [r.installmentNumber, r.newAmountCents]),
    [
      [1, 5000],
      [2, 13333],
      [3, 13333],
      [4, 13334],
    ]
  );
  assert.equal(finals.totalPaidAfterCents + finals.totalOutstandingAfterCents, 45000);
});
