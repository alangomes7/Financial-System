import assert from "node:assert/strict";
import test from "node:test";
import {
  applyPaymentDayToDateString,
  calculateMonthlyDueDate,
  extractDayOfMonth,
  generateInstallmentSchedulePreview,
  isValidPaymentDay,
} from "../src/lib/installment-schedule.ts";

test("payment day validation accepts 1..28 and rejects 0, 29, 30, 31", () => {
  assert.equal(isValidPaymentDay(1), true);
  assert.equal(isValidPaymentDay(15), true);
  assert.equal(isValidPaymentDay(28), true);
  assert.equal(isValidPaymentDay(0), false);
  assert.equal(isValidPaymentDay(29), false);
  assert.equal(isValidPaymentDay(30), false);
  assert.equal(isValidPaymentDay(31), false);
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
