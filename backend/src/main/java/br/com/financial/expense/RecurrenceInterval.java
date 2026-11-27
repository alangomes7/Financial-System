package br.com.financial.expense;

import java.time.LocalDate;

public enum RecurrenceInterval {
  WEEKLY,
  BIWEEKLY,
  MONTHLY,
  QUARTERLY,
  YEARLY;

  public LocalDate advance(LocalDate baseDate, int steps) {
    if (steps <= 0) {
      return baseDate;
    }
    return switch (this) {
      case WEEKLY -> baseDate.plusWeeks(steps);
      case BIWEEKLY -> baseDate.plusWeeks((long) steps * 2);
      case MONTHLY -> baseDate.plusMonths(steps);
      case QUARTERLY -> baseDate.plusMonths((long) steps * 3);
      case YEARLY -> baseDate.plusYears(steps);
    };
  }
}
