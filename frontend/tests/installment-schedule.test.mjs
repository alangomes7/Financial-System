import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import { ptBR } from "../src/lib/translations/pt-BR.ts";
import {
  applyPaymentDayToDateString,
  buildInstallmentSubmissionPayload,
  buildReconfigurationSchedulePreview,
  buildReconfigurationSubmissionPayload,
  buildSalePaymentSubmissionPayload,
  calculateDownPaymentSummary,
  calculateFlexibleInstallmentSchedule,
  calculateMonthlyDueDate,
  extractDayOfMonth,
  generateInstallmentSchedulePreview,
  getDaysInMonth,
  isValidPaymentDay,
  partitionInstallmentsForReconfiguration,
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
  assert.equal(reservationsPageSrc.includes("buildSalePaymentSubmissionPayload"), true);
  assert.equal(reservationsPageSrc.includes("paymentDay: paymentPayload.paymentDay"), true);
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

test("Reconfiguration partitions fully paid as read-only and partially paid with outstanding balance", () => {
  const partition = partitionInstallmentsForReconfiguration({
    totalSaleAmount: 900,
    totalRecordedPayments: 400,
    installments: [
      {
        id: "inst-paid",
        installmentNumber: 1,
        amount: 300,
        originalAmount: 300,
        paidAmount: 300,
        outstandingBalance: 0,
        dueDate: "2027-01-15",
        description: "Quitada",
        manualAmount: false,
      },
      {
        id: "inst-partial",
        installmentNumber: 2,
        amount: 300,
        originalAmount: 300,
        paidAmount: 100,
        outstandingBalance: 200,
        dueDate: "2027-02-15",
        description: "Parcial",
        manualAmount: false,
      },
      {
        id: "inst-unpaid",
        installmentNumber: 3,
        amount: 300,
        originalAmount: 300,
        paidAmount: 0,
        outstandingBalance: 300,
        dueDate: "2027-03-15",
        description: "",
        manualAmount: false,
      },
    ],
  });

  assert.equal(partition.totalSaleAmount, 900);
  assert.equal(partition.totalRecordedPayments, 400);
  assert.equal(partition.totalOutstandingBalance, 500);
  assert.equal(partition.fullyPaidInstallments.length, 1);
  assert.equal(partition.fullyPaidInstallments[0].id, "inst-paid");
  assert.equal(partition.fullyPaidInstallments[0].kind, "FULLY_PAID");
  assert.equal(partition.partiallyPaidInstallments.length, 1);
  assert.equal(partition.partiallyPaidInstallments[0].id, "inst-partial");
  assert.equal(partition.partiallyPaidInstallments[0].paidAmount, 100);
  assert.equal(partition.partiallyPaidInstallments[0].outstandingBalance, 200);
  assert.equal(partition.unpaidDrafts.length, 1);
  assert.equal(partition.unpaidDrafts[0].id, "inst-unpaid");
  assert.equal(partition.hasPreservedPayments, true);
});

test("Reconfiguration preview redistributes ONLY outstanding balance (300 original / 100 paid / 200 redistributed)", () => {
  const partition = partitionInstallmentsForReconfiguration({
    totalSaleAmount: 300,
    totalRecordedPayments: 100,
    installments: [
      {
        id: "p1",
        installmentNumber: 1,
        amount: 300,
        originalAmount: 300,
        paidAmount: 100,
        outstandingBalance: 200,
        dueDate: "2027-01-15",
        description: "Parcela única",
        manualAmount: false,
      },
    ],
  });

  // Creates 1 default draft row when all installments were partially paid
  assert.equal(partition.unpaidDrafts.length, 1);

  const previewEqual = buildReconfigurationSchedulePreview({
    totalSaleAmount: partition.totalSaleAmount,
    totalRecordedPayments: partition.totalRecordedPayments,
    preservedInstallments: partition.preservedHistoricalInstallments,
    mode: "EQUAL",
    installmentCount: 3,
    drafts: partition.unpaidDrafts,
    firstDueDate: "2027-02-15",
    paymentDay: 15,
  });

  assert.equal(previewEqual.valid, true);
  assert.equal(previewEqual.outstandingBalance, 200);
  assert.equal(previewEqual.preservedRows.length, 1);
  assert.equal(previewEqual.preservedRows[0].readOnly, true);
  assert.equal(previewEqual.preservedRows[0].finalAmount, 100);
  assert.equal(previewEqual.preservedRows[0].redistributedBalance, 200);
  assert.deepEqual(
    previewEqual.newOutstandingCalculation.installments.map((i) => i.amount),
    [66.67, 66.67, 66.66]
  );
  assert.equal(previewEqual.totalInstallmentsAfter, 4);

  const previewCustom = buildReconfigurationSchedulePreview({
    totalSaleAmount: partition.totalSaleAmount,
    totalRecordedPayments: partition.totalRecordedPayments,
    preservedInstallments: partition.preservedHistoricalInstallments,
    mode: "CUSTOM",
    installmentCount: 2,
    drafts: [
      {
        id: null,
        key: "n1",
        manualAmount: true,
        amountInput: "50.00",
        dueDate: "2027-02-15",
        description: "Entrada saldo",
        paidAmount: 0,
      },
      {
        id: null,
        key: "n2",
        manualAmount: false,
        amountInput: "",
        dueDate: "2027-03-15",
        description: "",
        paidAmount: 0,
      },
    ],
    firstDueDate: "2027-02-15",
    paymentDay: 15,
  });

  assert.equal(previewCustom.valid, true);
  assert.deepEqual(
    previewCustom.newOutstandingCalculation.installments.map((i) => i.amount),
    [50, 150]
  );

  // Submission payload MUST exclude preserved paid installment IDs
  const payload = buildReconfigurationSubmissionPayload({
    mode: "CUSTOM",
    firstDueDate: "2027-02-15",
    paymentDay: 15,
    preservedInstallmentIds: ["p1"],
    newOutstandingInstallments: [
      {
        id: "p1",
        key: "leaked-paid",
        installmentNumber: 1,
        amount: 999,
        manualAmount: true,
        dueDate: "2027-02-15",
        description: "should be stripped",
        paidAmount: 100,
      },
      ...previewCustom.newOutstandingCalculation.installments,
    ],
  });

  assert.equal(payload.installmentCount, 2);
  assert.equal(payload.installments.length, 2);
  assert.equal(
    payload.installments.some((i) => i.id === "p1"),
    false
  );
  assert.deepEqual(
    payload.installments.map((i) => i.amount),
    [50, null]
  );
});

test("Reconfiguration UI displays pt-BR preservation notice, read-only history, and outstanding balance", () => {
  assert.equal(
    ptBR.reservations.reconfigPreservationNotice,
    "Parcelas já pagas e valores recebidos serão preservados. Somente os valores pendentes serão redistribuídos conforme a nova configuração."
  );

  const configuratorSrc = fs.readFileSync(
    path.resolve("src/components/installments/InstallmentScheduleConfigurator.tsx"),
    "utf8"
  );
  const detailPageSrc = fs.readFileSync(
    path.resolve("src/app/reservations/detail/page.tsx"),
    "utf8"
  );

  assert.equal(configuratorSrc.includes("reconfigPreservationNotice"), true);
  assert.equal(configuratorSrc.includes("reconfigPreservedSectionTitle"), true);
  assert.equal(configuratorSrc.includes("reconfigFullyPaidLockedBadge"), true);
  assert.equal(configuratorSrc.includes("reconfigPartiallyPaidBadge"), true);
  assert.equal(configuratorSrc.includes("reconfigReadOnlyBadge"), true);
  assert.equal(configuratorSrc.includes("reconfigNewScheduleSectionTitle"), true);
  assert.equal(configuratorSrc.includes("reconfigCombinedTotal"), true);

  assert.equal(detailPageSrc.includes("partitionInstallmentsForReconfiguration"), true);
  assert.equal(detailPageSrc.includes("buildReconfigurationSchedulePreview"), true);
  assert.equal(detailPageSrc.includes("buildReconfigurationSubmissionPayload"), true);
  assert.equal(detailPageSrc.includes("isReconfiguration"), true);
  assert.equal(detailPageSrc.includes("reconfigOriginalAmountLabel"), true);
});

test("Down payment calculation handles partial, zero, full upfront, and invalid values", () => {
  // Example: R$ 1,000.00 - R$ 300.00 = R$ 700.00
  const partial = calculateDownPaymentSummary({
    totalSaleAmount: 1000,
    downPaymentAmount: 300,
    downPaymentMethod: "PIX",
  });
  assert.equal(partial.valid, true);
  assert.equal(partial.remainingBalance, 700);
  assert.equal(partial.hasDownPayment, true);
  assert.equal(partial.isFullyPaidUpfront, false);

  // Zero down payment
  const zero = calculateDownPaymentSummary({
    totalSaleAmount: 1000,
    downPaymentAmount: 0,
    downPaymentMethod: "PIX",
  });
  assert.equal(zero.valid, true);
  assert.equal(zero.remainingBalance, 1000);
  assert.equal(zero.hasDownPayment, false);
  assert.equal(zero.isFullyPaidUpfront, false);

  // Full upfront payment
  const full = calculateDownPaymentSummary({
    totalSaleAmount: 1000,
    downPaymentAmount: 1000,
    downPaymentMethod: "CASH",
  });
  assert.equal(full.valid, true);
  assert.equal(full.remainingBalance, 0);
  assert.equal(full.isFullyPaidUpfront, true);

  // Negative down payment rejected
  const neg = calculateDownPaymentSummary({
    totalSaleAmount: 1000,
    downPaymentAmount: -50,
    downPaymentMethod: "PIX",
  });
  assert.equal(neg.valid, false);
  assert.equal(neg.error, "NEGATIVE_DOWN_PAYMENT");

  // Exceeding sale total rejected
  const over = calculateDownPaymentSummary({
    totalSaleAmount: 1000,
    downPaymentAmount: 1000.01,
    downPaymentMethod: "PIX",
  });
  assert.equal(over.valid, false);
  assert.equal(over.error, "EXCEEDS_SALE_TOTAL");

  // Missing payment method rejected when down payment > 0
  const noMethod = calculateDownPaymentSummary({
    totalSaleAmount: 1000,
    downPaymentAmount: 300,
    downPaymentMethod: "",
  });
  assert.equal(noMethod.valid, false);
  assert.equal(noMethod.error, "MISSING_PAYMENT_METHOD");
});

test("Remaining balance preview uses final-installment rounding and handles day 31 & leap year", () => {
  const exact4 = calculateFlexibleInstallmentSchedule({
    mode: "EQUAL",
    totalAmount: 700,
    installmentCount: 4,
    drafts: [],
    firstDueDate: "2027-02-15",
    paymentDay: 15,
    finalInstallmentRounding: true,
  });
  assert.equal(exact4.valid, true);
  assert.deepEqual(
    exact4.installments.map((i) => i.amount),
    [175, 175, 175, 175]
  );

  const rounded3 = calculateFlexibleInstallmentSchedule({
    mode: "EQUAL",
    totalAmount: 700,
    installmentCount: 3,
    drafts: [],
    firstDueDate: "2028-01-31",
    paymentDay: 31,
    finalInstallmentRounding: true,
  });
  assert.equal(rounded3.valid, true);
  assert.deepEqual(
    rounded3.installments.map((i) => i.amount),
    [233.33, 233.33, 233.34]
  );
  assert.deepEqual(
    rounded3.installments.map((i) => i.dueDate),
    ["2028-01-31", "2028-02-29", "2028-03-31"]
  );
});

test("Sale payment submission payload includes down payment and clears installments when paid upfront", () => {
  const partialCalc = calculateFlexibleInstallmentSchedule({
    mode: "EQUAL",
    totalAmount: 700,
    installmentCount: 4,
    drafts: [],
    firstDueDate: "2027-02-15",
    paymentDay: 15,
    finalInstallmentRounding: true,
  });
  const partialPayload = buildSalePaymentSubmissionPayload({
    totalSaleAmount: 1000,
    downPaymentAmount: 300,
    downPaymentMethod: "PIX",
    downPaymentDate: "2027-01-10T12:00:00.000Z",
    clientRequestId: "uuid-123",
    splitInstallments: true,
    mode: "EQUAL",
    installmentCount: 4,
    firstDueDate: "2027-02-15",
    paymentDay: 15,
    calculatedInstallments: partialCalc.installments,
  });
  assert.equal(partialPayload.downPaymentAmount, 300);
  assert.equal(partialPayload.downPaymentMethod, "PIX");
  assert.equal(partialPayload.downPaymentDate, "2027-01-10T12:00:00.000Z");
  assert.equal(partialPayload.clientRequestId, "uuid-123");
  assert.equal(partialPayload.installmentCount, 4);

  const fullPayload = buildSalePaymentSubmissionPayload({
    totalSaleAmount: 1000,
    downPaymentAmount: 1000,
    downPaymentMethod: "CASH",
    downPaymentDate: "2027-01-10T12:00:00.000Z",
    clientRequestId: "uuid-456",
    splitInstallments: true,
    mode: "EQUAL",
    installmentCount: 4,
    firstDueDate: "2027-02-15",
    paymentDay: 15,
    calculatedInstallments: partialCalc.installments,
  });
  assert.equal(fullPayload.downPaymentAmount, 1000);
  assert.equal(fullPayload.installmentCount, null);
  assert.equal(fullPayload.installments, null);
});

test("Reconfiguration preview supports optional down payment settling full remaining balance and pt-BR labels", () => {
  const fullSettle = buildReconfigurationSchedulePreview({
    totalSaleAmount: 600,
    totalRecordedPayments: 200,
    preservedInstallments: [],
    mode: "EQUAL",
    installmentCount: 2,
    drafts: [],
    firstDueDate: "2027-03-15",
    paymentDay: 15,
    additionalDownPaymentAmount: 400,
  });
  assert.equal(fullSettle.valid, true);
  assert.equal(fullSettle.isFullyPaidWithDownPayment, true);
  assert.equal(fullSettle.effectiveRemainingBalance, 0);
  assert.equal(fullSettle.newOutstandingCalculation.installments.length, 0);

  const overDp = buildReconfigurationSchedulePreview({
    totalSaleAmount: 600,
    totalRecordedPayments: 200,
    preservedInstallments: [],
    mode: "EQUAL",
    installmentCount: 2,
    drafts: [],
    firstDueDate: "2027-03-15",
    paymentDay: 15,
    additionalDownPaymentAmount: 500,
  });
  assert.equal(overDp.valid, false);
  assert.equal(overDp.downPaymentError, "EXCEEDS_REMAINING_BALANCE");

  assert.equal(ptBR.reservations.downPaymentAmount, "Valor de entrada");
  assert.equal(ptBR.reservations.downPaymentDate, "Data da entrada");
  assert.equal(ptBR.reservations.downPaymentMethod, "Forma de pagamento da entrada");
  assert.equal(ptBR.reservations.remainingBalanceLabel, "Valor restante");
  assert.equal(ptBR.reservations.splitRemainingBalance, "Parcelar valor restante");
  assert.equal(ptBR.reservations.installmentQuantityLabel, "Quantidade de parcelas");
  assert.equal(ptBR.reservations.dueDayShortLabel, "Dia de vencimento");

  const reservationsSrc = fs.readFileSync(
    path.resolve("src/app/reservations/page.tsx"),
    "utf8"
  );
  assert.equal(reservationsSrc.includes("calculateDownPaymentSummary"), true);
  assert.equal(reservationsSrc.includes("buildSalePaymentSubmissionPayload"), true);
  assert.equal(reservationsSrc.includes("downPaymentAmount"), true);
  assert.equal(reservationsSrc.includes("splitRemainingBalance"), true);
});
