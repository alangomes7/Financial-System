package br.com.financial.reservation.entity;

/** Payment progress of a reservation. Derived from confirmed payments, never stored. */
public enum ReservationFinancialStatus {
  UNPAID,
  PARTIALLY_PAID,
  PAID,
  CANCELLED
}
