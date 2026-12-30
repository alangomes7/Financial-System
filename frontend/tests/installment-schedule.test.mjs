import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import { ptBR } from "../src/lib/translations/pt-BR.ts";
import {
  applyPaymentDayToDateString,
  buildInstallmentSubmissionPayload,
  calculateFlexibleInstallmentSchedule,
  calculateMonthlyDueDate,
  extractDayOfMonth,
  generateInstallmentSchedulePreview,
  getDaysInMonth,
  isValidPaymentDay,
  resizeFlexibleInstallmentDrafts,
  resolveDueDateForYearMonth,
  wasDueDateAdjustedForShortMonth,
} from "../src/lib/installment-schedule.ts";

test("payment day validation accepts 1..31 and rejects invalid values", () => {
  assert.equal(isValidPaymentDay(1), true);
  assert.equal(isValidPaymentDay(15), true);
  assert.equal(isValidPaymentDay(28), true);
  assert.equal(isValidPaymentDay(29), true);
  assert.equal(isValidPaymentDay(30), true);
  assert.equal(isValidPaymentDay(31), true);
  assert.equal(isValidPaymentDay(0), false);
  assert.equal(isValidPaymentDay(-1), false);
  assert.equal(isValidPaymentDay(32), false);
  assert.equal(isValidPaymentDay(15.5), false);
  assert.equal(isValidPaymentDay(Number.NaN), false);
});

test("month length clamping handles February, leap years, 30-day months, and year boundaries", () => {
  assert.equal(getDaysInMonth(2027, 1), 31);
  assert.equal(getDaysInMonth(2027, 2), 28);
  assert.equal(getDaysInMonth(2028, 2), 29);
  assert.equal(getDaysInMonth(2027, 4), 30);

  assert.equal(resolveDueDateForYearMonth(2027, 1, 31), "2027-01-31");
  assert.equal(resolveDueDateForYearMonth(2027, 2, 31), "2027-02-28");
  assert.equal(resolveDueDateForYearMonth(2028, 2, 31), "2028-02-29");
  assert.equal(resolveDueDateForYearMonth(2027, 4, 31), "2027-04-30");
  assert.equal(resolveDueDateForYearMonth(2027, 2, 30), "2027-02-28");
  assert.equal(resolveDueDateForYearMonth(2028, 2, 29), "2028-02-29");
  assert.equal(resolveDueDateForYearMonth(2027, 2, 29), "2027-02-28");
  assert.equal(resolveDueDateForYearMonth(2027, 2, 15), "2027-02-15");

  assert.equal(applyPaymentDayToDateString("2027-02-10", 31), "2027-02-28");
  assert.equal(applyPaymentDayToDateString("2028-02-10", 31), "2028-02-29");

  assert.equal(wasDueDateAdjustedForShortMonth("2027-02-28", 31), true);
  assert.equal(wasDueDateAdjustedForShortMonth("2028-02-29", 31), true);
  assert.equal(wasDueDateAdjustedForShortMonth("2027-04-30", 31), true);
  assert.equal(wasDueDateAdjustedForShortMonth("2027-01-31", 31), false);
  assert.equal(wasDueDateAdjustedForShortMonth("2027-02-15", 15), false);

  const day31AcrossYearAndLeap = Array.from({ length: 15 }, (_, idx) =>
    calculateMonthlyDueDate("2026-12-31", idx, 31)
  );
  assert.deepEqual(day31AcrossYearAndLeap, [
    "2026-12-31",
    "2027-01-31",
    "2027-02-28",
    "2027-03-31",
    "2027-04-30",
    "2027-05-31",
    "2027-06-30",
    "2027-07-31",
    "2027-08-31",
    "2027-09-30",
    "2027-10-31",
    "2027-11-30",
    "2027-12-31",
    "2028-01-31",
    "2028-02-29",
  ]);
});

test("preview updates immediately when due day changes even with stale draft dates", () => {
  const staleDrafts = [
    { id: null, key: "d1", manualAmount: false, amountInput: "", dueDate: "2027-01-15", description: "" },
    { id: null, key: "d2", manualAmount: false, amountInput: "", dueDate: "2027-02-15", description: "" },
    { id: null, key: "d3", manualAmount: false, amountInput: "", dueDate: "2027-03-15", description: "" },
    { id: null, key: "d4", manualAmount: false, amountInput: "", dueDate: "2027-04-15", description: "" },
  ];

  const updated = calculateFlexibleInstallmentSchedule({
    mode: "EQUAL",
    totalAmount: 400,
    installmentCount: 4,
    drafts: staleDrafts,
    firstDueDate: "2027-01-31",
    paymentDay: 31,
  });

  assert.deepEqual(
    updated.installments.map((i) => i.dueDate),
    ["2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30"]
  );
});

test("buildInstallmentSubmissionPayload submits selected due day (1..31) and excludes invalid values", () => {
  const validPayload = buildInstallmentSubmissionPayload({
    splitInstallments: true,
    mode: "EQUAL",
    installmentCount: 4,
    firstDueDate: "2027-01-31",
    paymentDay: 31,
    calculatedInstallments: [],
  });
  assert.deepEqual(validPayload, {
    installmentCount: 4,
    firstDueDate: "2027-01-31",
    paymentDay: 31,
    installmentConfigurationMode: "EQUAL",
    installments: null,
  });

  const invalidDayPayload = buildInstallmentSubmissionPayload({
    splitInstallments: true,
    mode: "EQUAL",
    installmentCount: 4,
    firstDueDate: "2027-01-31",
    paymentDay: 32,
    calculatedInstallments: [],
  });
  assert.equal(invalidDayPayload.paymentDay, null);

  const zeroDayPayload = buildInstallmentSubmissionPayload({
    splitInstallments: true,
    mode: "EQUAL",
    installmentCount: 4,
    firstDueDate: "2027-01-31",
    paymentDay: 0,
    calculatedInstallments: [],
  });
  assert.equal(zeroDayPayload.paymentDay, null);
});

test("InstallmentScheduleConfigurator exposes pt-BR due day label, helper text, and 1..31 selector", () => {
  assert.equal(ptBR.reservations.paymentDayOptional, "Dia de vencimento das parcelas");
  assert.equal(
    ptBR.sales.paymentDayHint,
    "Nos meses sem esse dia, o vencimento será ajustado para o último dia do mês."
  );

  const configuratorSrc = fs.readFileSync(
    path.resolve("src/components/installments/InstallmentScheduleConfigurator.tsx"),
    "utf8"
  );
  const reservationsPageSrc = fs.readFileSync(
    path.resolve("src/app/reservations/page.tsx"),
    "utf8"
  );

  assert.equal(configuratorSrc.includes('id="installment-payment-day"'), true);
  assert.equal(configuratorSrc.includes("t.reservations.paymentDayOptional"), true);
  assert.equal(configuratorSrc.includes("t.sales.paymentDayHint"), true);
  assert.equal(configuratorSrc.includes("wasDueDateAdjustedForShortMonth"), true);
  assert.equal(configuratorSrc.includes("disabled={!firstDueDate}"), false);
  assert.equal(reservationsPageSrc.includes("buildInstallmentSubmissionPayload"), true);
  assert.equal(reservationsPageSrc.includes("paymentDay: installmentPayload.paymentDay"), true);
});

test("calculateMonthlyDueDate preserves chosen payment day across February and year rollovers", () => {
  const day15 = Array.from({ length: 5 }, (_, idx) =>
    calculateMonthlyDueDate("2027-01-15", idx, 15)
  );
  assert.deepEqual(day15, [
    "2027-01-15",
    "2027-02-15",
    "2027-03-15",
    "2027-04-15",
    "2027-05-15",
  ]);

  const day27AcrossYear = Array.from({ length: 5 }, (_, idx) =>
    calculateMonthlyDueDate("2026-11-27", idx, 27)
  );
  assert.deepEqual(day27AcrossYear, [
    "2026-11-27",
    "2026-12-27",
    "2027-01-27",
    "2027-02-27",
    "2027-03-27",
  ]);

  const day28LeapYear = Array.from({ length: 3 }, (_, idx) =>
    calculateMonthlyDueDate("2028-01-28", idx, 28)
  );
  assert.deepEqual(day28LeapYear, [
    "2028-01-28",
    "2028-02-28",
    "2028-03-28",
  ]);
});

test("applyPaymentDayToDateString and generateInstallmentSchedulePreview match backend calculation", () => {
  assert.equal(extractDayOfMonth("2027-01-15"), 15);
  assert.equal(applyPaymentDayToDateString("2027-01-31", 27), "2027-01-27");

  const preview = generateInstallmentSchedulePreview(100, 3, "2027-01-15", 15);
  assert.deepEqual(preview, [
    { number: 1, dueDate: "2027-01-15", amount: 33.34 },
    { number: 2, dueDate: "2027-02-15", amount: 33.33 },
    { number: 3, dueDate: "2027-03-15", amount: 33.33 },
  ]);
});

test("Scenario A: fully custom installments summing to R$ 10,000.00", () => {
  const amounts = [1000, 1000, 1000, 1000, 1000, 2000, 2000, 1000];
  const drafts = amounts.map((amt, idx) => ({
    key: `a-${idx}`,
    manualAmount: true,
    amountInput: amt.toFixed(2),
    dueDate: "",
    description: idx === 5 ? "Balloon 1" : "",
  }));

  const res = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 10000,
    installmentCount: 8,
    drafts,
  });

  assert.equal(res.valid, true);
  assert.equal(res.status, "BALANCED");
  assert.equal(res.totalManualAmount, 10000);
  assert.equal(res.totalAutomaticAmount, 0);
  assert.equal(res.totalScheduledAmount, 10000);
  assert.deepEqual(
    res.installments.map((i) => i.amount),
    amounts
  );
});

test("Scenario B & C: custom initial installments + automatic final distribution (with rounding)", () => {
  // Scenario B: 10 installments, first 5 @ 1000 -> remaining 5 @ 1000
  const draftsB = Array.from({ length: 10 }, (_, idx) => ({
    key: `b-${idx}`,
    manualAmount: idx < 5,
    amountInput: idx < 5 ? "1000.00" : "",
    dueDate: "",
    description: "",
  }));
  const resB = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 10000,
    installmentCount: 10,
    drafts: draftsB,
  });
  assert.equal(resB.valid, true);
  assert.equal(resB.totalManualAmount, 5000);
  assert.equal(resB.totalAutomaticAmount, 5000);
  assert.deepEqual(
    resB.installments.map((i) => i.amount),
    Array(10).fill(1000)
  );

  // Scenario C: 8 installments, first 5 @ 1000 -> remaining 3 auto = 1666.67, 1666.67, 1666.66
  const draftsC = Array.from({ length: 8 }, (_, idx) => ({
    key: `c-${idx}`,
    manualAmount: idx < 5,
    amountInput: idx < 5 ? "1000.00" : "",
    dueDate: "",
    description: "",
  }));
  const resC = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 10000,
    installmentCount: 8,
    drafts: draftsC,
  });
  assert.equal(resC.valid, true);
  assert.equal(resC.totalScheduledAmount, 10000);
  assert.deepEqual(
    resC.installments.map((i) => i.amount),
    [1000, 1000, 1000, 1000, 1000, 1666.67, 1666.67, 1666.66]
  );
});

test("Scenario D: custom final installments + automatic initial distribution", () => {
  const draftsD = Array.from({ length: 10 }, (_, idx) => {
    if (idx === 7) return { key: `d-${idx}`, manualAmount: true, amountInput: "500.00", dueDate: "", description: "" };
    if (idx === 8) return { key: `d-${idx}`, manualAmount: true, amountInput: "1000.00", dueDate: "", description: "" };
    if (idx === 9) return { key: `d-${idx}`, manualAmount: true, amountInput: "1500.00", dueDate: "", description: "" };
    return { key: `d-${idx}`, manualAmount: false, amountInput: "", dueDate: "", description: "" };
  });

  const resD = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 10000,
    installmentCount: 10,
    drafts: draftsD,
  });
  assert.equal(resD.valid, true);
  assert.equal(resD.totalManualAmount, 3000);
  assert.equal(resD.totalAutomaticAmount, 7000);
  assert.deepEqual(
    resD.installments.map((i) => i.amount),
    [1000, 1000, 1000, 1000, 1000, 1000, 1000, 500, 1000, 1500]
  );
});

test("Scenario E: custom installments at both ends + middle 6 auto with exact backend rounding", () => {
  const draftsE = Array.from({ length: 10 }, (_, idx) => {
    if (idx === 0 || idx === 1) {
      return { key: `e-${idx}`, manualAmount: true, amountInput: "500.00", dueDate: "", description: "" };
    }
    if (idx === 8) {
      return { key: `e-${idx}`, manualAmount: true, amountInput: "1500.00", dueDate: "", description: "" };
    }
    if (idx === 9) {
      return { key: `e-${idx}`, manualAmount: true, amountInput: "2000.00", dueDate: "", description: "" };
    }
    return { key: `e-${idx}`, manualAmount: false, amountInput: "", dueDate: "", description: "" };
  });

  const resE = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 10000,
    installmentCount: 10,
    drafts: draftsE,
  });

  assert.equal(resE.valid, true);
  assert.equal(resE.totalManualAmount, 4500);
  assert.equal(resE.totalAutomaticAmount, 5500);
  assert.equal(resE.totalScheduledAmount, 10000);
  assert.deepEqual(
    resE.installments.map((i) => i.amount),
    [500, 500, 916.67, 916.67, 916.67, 916.67, 916.67, 916.65, 1500, 2000]
  );
});

test("middle manual configuration, return to automatic, and validation errors", () => {
  // Middle manual + resize preserves manual entries without overwriting them
  const initial = resizeFlexibleInstallmentDrafts([], 4, "2027-01-15", 15);
  initial[1] = { ...initial[1], manualAmount: true, amountInput: "400.00" };
  initial[2] = { ...initial[2], manualAmount: true, amountInput: "200.00" };
  const grown = resizeFlexibleInstallmentDrafts(initial, 5, "2027-01-15", 15);
  assert.equal(grown[1].manualAmount, true);
  assert.equal(grown[1].amountInput, "400.00");

  const resMid = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 1000,
    installmentCount: 5,
    drafts: grown,
  });
  assert.equal(resMid.valid, true);
  assert.deepEqual(
    resMid.installments.map((i) => i.amount),
    [133.33, 400, 200, 133.33, 133.34]
  );

  // Return #3 back to automatic -> #2 manual 400 is untouched, remaining 600 / 4 = 150
  grown[2] = { ...grown[2], manualAmount: false, amountInput: "" };
  const resReturned = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 1000,
    installmentCount: 5,
    drafts: grown,
  });
  assert.equal(resReturned.valid, true);
  assert.deepEqual(
    resReturned.installments.map((i) => i.amount),
    [150, 400, 150, 150, 150]
  );

  // Exceeding sale total -> status EXCEEDING, valid false
  const exceeding = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 1000,
    installmentCount: 3,
    drafts: [
      { key: "x1", manualAmount: true, amountInput: "700.00", dueDate: "", description: "" },
      { key: "x2", manualAmount: true, amountInput: "500.00", dueDate: "", description: "" },
      { key: "x3", manualAmount: false, amountInput: "", dueDate: "", description: "" },
    ],
  });
  assert.equal(exceeding.valid, false);
  assert.equal(exceeding.status, "EXCEEDING");

  // Incomplete all-manual schedule -> status INCOMPLETE, valid false, allManualMismatch true
  const incomplete = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 1000,
    installmentCount: 2,
    drafts: [
      { key: "i1", manualAmount: true, amountInput: "400.00", dueDate: "", description: "" },
      { key: "i2", manualAmount: true, amountInput: "400.00", dueDate: "", description: "" },
    ],
  });
  assert.equal(incomplete.valid, false);
  assert.equal(incomplete.status, "INCOMPLETE");
  assert.equal(incomplete.allManualMismatch, true);

  // Below already confirmed paid amount -> valid false, hasBelowPaidInstallment true
  const belowPaid = calculateFlexibleInstallmentSchedule({
    mode: "CUSTOM",
    totalAmount: 1000,
    installmentCount: 2,
    drafts: [
      { key: "p1", manualAmount: true, amountInput: "300.00", dueDate: "", description: "", paidAmount: 500 },
      { key: "p2", manualAmount: false, amountInput: "", dueDate: "", description: "" },
    ],
  });
  assert.equal(belowPaid.valid, false);
  assert.equal(belowPaid.hasBelowPaidInstallment, true);
});
