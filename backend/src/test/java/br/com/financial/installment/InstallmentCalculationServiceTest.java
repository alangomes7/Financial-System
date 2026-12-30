package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.installment.service.InstallmentCalculationService;
import br.com.financial.installment.service.InstallmentCalculationService.CustomInstallmentSpec;
import br.com.financial.installment.service.InstallmentCalculationService.GeneratedInstallment;
import br.com.financial.installment.service.InstallmentCalculationService.ScheduleCalculationSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class InstallmentCalculationServiceTest {

  private final InstallmentCalculationService service = new InstallmentCalculationService();

  @Test
  void shouldDistributeRemainderCentsEvenlyAndUseMonthlyScheduleByDefault() {
    LocalDate firstDueDate = LocalDate.of(2026, 1, 31);
    List<GeneratedInstallment> schedule =
        service.generateSchedule(new BigDecimal("100.00"), 3, firstDueDate, null);

    assertThat(schedule).hasSize(3);
    assertThat(schedule.get(0).installmentNumber()).isEqualTo(1);
    assertThat(schedule.get(0).amount()).isEqualByComparingTo("33.34");
    assertThat(schedule.get(0).dueDate()).isEqualTo(LocalDate.of(2026, 1, 31));
    assertThat(schedule.get(0).manualAmount()).isFalse();

    assertThat(schedule.get(1).installmentNumber()).isEqualTo(2);
    assertThat(schedule.get(1).amount()).isEqualByComparingTo("33.33");
    assertThat(schedule.get(1).dueDate()).isEqualTo(LocalDate.of(2026, 2, 28));

    assertThat(schedule.get(2).installmentNumber()).isEqualTo(3);
    assertThat(schedule.get(2).amount()).isEqualByComparingTo("33.33");
    assertThat(schedule.get(2).dueDate()).isEqualTo(LocalDate.of(2026, 3, 31));

    BigDecimal sum =
        schedule.stream().map(GeneratedInstallment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(sum).isEqualByComparingTo("100.00");
  }

  @Test
  void shouldSupportCustomDayIntervalsAndZeroTotalSingleInstallment() {
    LocalDate firstDueDate = LocalDate.of(2026, 5, 1);
    List<GeneratedInstallment> fixedInterval =
        service.generateSchedule(new BigDecimal("10.01"), 2, firstDueDate, 15);

    assertThat(fixedInterval.get(0).amount()).isEqualByComparingTo("5.01");
    assertThat(fixedInterval.get(0).dueDate()).isEqualTo(LocalDate.of(2026, 5, 1));
    assertThat(fixedInterval.get(1).amount()).isEqualByComparingTo("5.00");
    assertThat(fixedInterval.get(1).dueDate()).isEqualTo(LocalDate.of(2026, 5, 16));

    List<GeneratedInstallment> zeroInstallment =
        service.generateSchedule(BigDecimal.ZERO, 1, firstDueDate, null);
    assertThat(zeroInstallment).hasSize(1);
    assertThat(zeroInstallment.getFirst().amount()).isEqualByComparingTo("0.00");
  }

  @Test
  void shouldRejectInvalidSchedules() {
    LocalDate dueDate = LocalDate.of(2026, 5, 1);

    assertThatThrownBy(() -> service.generateSchedule(new BigDecimal("-1.00"), 1, dueDate, null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> service.generateSchedule(BigDecimal.ZERO, 2, dueDate, null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> service.generateSchedule(new BigDecimal("0.02"), 3, dueDate, null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> service.generateSchedule(new BigDecimal("10.00"), 0, dueDate, null))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> service.generateSchedule(new BigDecimal("10.00"), 2, dueDate, 0))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.generateSchedule(new BigDecimal("10.00"), 2, dueDate, null, 0))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.generateSchedule(new BigDecimal("10.00"), 2, dueDate, null, 32))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.generateCustomSchedule(
                new BigDecimal("10.00"),
                List.of(manual("10.00", null)),
                dueDate,
                null,
                0))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.generateCustomSchedule(
                new BigDecimal("10.00"),
                List.of(manual("10.00", null)),
                dueDate,
                null,
                32))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.recalculateMonthlyDueDates(2, dueDate, 0))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.recalculateMonthlyDueDates(2, dueDate, 32))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.resolveDueDateForMonth(YearMonth.of(2027, 2), 0))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.resolveDueDateForMonth(YearMonth.of(2027, 2), 32))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void shouldHandleDays1To31AcrossMonthLengthsLeapYearsAndYearTransitions() {
    // Day 1
    assertThat(service.recalculateMonthlyDueDates(3, LocalDate.of(2026, 12, 1), 1))
        .containsExactly(
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 2, 1));

    // Day 15 (including February 15)
    assertThat(service.recalculateMonthlyDueDates(3, LocalDate.of(2027, 1, 15), 15))
        .containsExactly(
            LocalDate.of(2027, 1, 15),
            LocalDate.of(2027, 2, 15),
            LocalDate.of(2027, 3, 15));

    // Day 28
    assertThat(service.recalculateMonthlyDueDates(3, LocalDate.of(2027, 1, 28), 28))
        .containsExactly(
            LocalDate.of(2027, 1, 28),
            LocalDate.of(2027, 2, 28),
            LocalDate.of(2027, 3, 28));

    // Day 29 in leap year (2028) vs non-leap year (2027)
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2028, 2), 29))
        .isEqualTo(LocalDate.of(2028, 2, 29));
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2027, 2), 29))
        .isEqualTo(LocalDate.of(2027, 2, 28));

    // Day 30 in February (non-leap & leap)
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2027, 2), 30))
        .isEqualTo(LocalDate.of(2027, 2, 28));
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2028, 2), 30))
        .isEqualTo(LocalDate.of(2028, 2, 29));

    // Day 31 in January, Feb non-leap, Feb leap, and April
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2027, 1), 31))
        .isEqualTo(LocalDate.of(2027, 1, 31));
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2027, 2), 31))
        .isEqualTo(LocalDate.of(2027, 2, 28));
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2028, 2), 31))
        .isEqualTo(LocalDate.of(2028, 2, 29));
    assertThat(service.resolveDueDateForMonth(YearMonth.of(2027, 4), 31))
        .isEqualTo(LocalDate.of(2027, 4, 30));

    // 15 consecutive installments starting Dec 2026 with day 31 (year transitions + leap year, no drift)
    List<GeneratedInstallment> longSchedule =
        service.generateSchedule(
            new BigDecimal("1500.00"), 15, LocalDate.of(2026, 12, 31), null, 31);
    assertThat(longSchedule).hasSize(15);
    assertThat(longSchedule)
        .extracting(GeneratedInstallment::installmentNumber)
        .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15);
    assertThat(longSchedule)
        .extracting(GeneratedInstallment::dueDate)
        .containsExactly(
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2027, 1, 31),
            LocalDate.of(2027, 2, 28),
            LocalDate.of(2027, 3, 31),
            LocalDate.of(2027, 4, 30),
            LocalDate.of(2027, 5, 31),
            LocalDate.of(2027, 6, 30),
            LocalDate.of(2027, 7, 31),
            LocalDate.of(2027, 8, 31),
            LocalDate.of(2027, 9, 30),
            LocalDate.of(2027, 10, 31),
            LocalDate.of(2027, 11, 30),
            LocalDate.of(2027, 12, 31),
            LocalDate.of(2028, 1, 31),
            LocalDate.of(2028, 2, 29));
    // Verify strictly chronological ordering
    for (int i = 1; i < longSchedule.size(); i++) {
      assertThat(longSchedule.get(i).dueDate()).isAfter(longSchedule.get(i - 1).dueDate());
    }
  }

  @Test
  void shouldPreserveSelectedPaymentDayAcrossMonthsYearsAndLeapYears() {
    List<GeneratedInstallment> day15 =
        service.generateSchedule(
            new BigDecimal("500.00"), 5, LocalDate.of(2027, 1, 15), null, 15);
    assertThat(day15)
        .extracting(GeneratedInstallment::dueDate)
        .containsExactly(
            LocalDate.of(2027, 1, 15),
            LocalDate.of(2027, 2, 15),
            LocalDate.of(2027, 3, 15),
            LocalDate.of(2027, 4, 15),
            LocalDate.of(2027, 5, 15));

    List<GeneratedInstallment> day27 =
        service.generateSchedule(
            new BigDecimal("1000.00"), 5, LocalDate.of(2026, 11, 27), null, 27);
    assertThat(day27)
        .extracting(GeneratedInstallment::dueDate)
        .containsExactly(
            LocalDate.of(2026, 11, 27),
            LocalDate.of(2026, 12, 27),
            LocalDate.of(2027, 1, 27),
            LocalDate.of(2027, 2, 27),
            LocalDate.of(2027, 3, 27));

    List<GeneratedInstallment> day28 =
        service.generateSchedule(
            new BigDecimal("300.00"), 3, LocalDate.of(2028, 1, 28), null, 28);
    assertThat(day28)
        .extracting(GeneratedInstallment::dueDate)
        .containsExactly(
            LocalDate.of(2028, 1, 28),
            LocalDate.of(2028, 2, 28),
            LocalDate.of(2028, 3, 28));

    List<LocalDate> recalculated =
        service.recalculateMonthlyDueDates(14, LocalDate.of(2026, 12, 1), 1);
    assertThat(recalculated).hasSize(14);
    assertThat(recalculated.getFirst()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(recalculated.get(2)).isEqualTo(LocalDate.of(2027, 2, 1));
    assertThat(recalculated.getLast()).isEqualTo(LocalDate.of(2028, 1, 1));
  }

  @Test
  void scenarioA_shouldValidateFullyCustomInstallments() {
    List<CustomInstallmentSpec> specs =
        List.of(
            manual("1000.00", "Entrada 1"),
            manual("1000.00", null),
            manual("1000.00", null),
            manual("1000.00", null),
            manual("1000.00", null),
            manual("2000.00", "Reforco 1"),
            manual("2000.00", "Reforco 2"),
            manual("1000.00", "Final"));

    ScheduleCalculationSummary result =
        service.generateCustomSchedule(
            new BigDecimal("10000.00"), specs, LocalDate.of(2027, 1, 10), null, 10);

    assertThat(result.installments()).hasSize(8);
    assertThat(result.totalManualAmount()).isEqualByComparingTo("10000.00");
    assertThat(result.totalAutomaticAmount()).isEqualByComparingTo("0.00");
    assertThat(result.totalScheduledAmount()).isEqualByComparingTo("10000.00");
    assertThat(result.installments())
        .extracting(GeneratedInstallment::amount)
        .containsExactly(
            new BigDecimal("1000.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("1000.00"),
            new BigDecimal("2000.00"),
            new BigDecimal("2000.00"),
            new BigDecimal("1000.00"));
    assertThat(result.installments()).allMatch(GeneratedInstallment::manualAmount);
    assertThat(result.installments().get(5).description()).isEqualTo("Reforco 1");
  }

  @Test
  void scenarioB_shouldDistributeCustomInitialInstallmentsAndEqualAutomaticRemainder() {
    List<CustomInstallmentSpec> specs = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      specs.add(manual("1000.00", null));
    }
    for (int i = 0; i < 5; i++) {
      specs.add(auto());
    }

    ScheduleCalculationSummary result =
        service.generateCustomSchedule(new BigDecimal("10000.00"), specs, null, null, null);

    assertThat(result.totalManualAmount()).isEqualByComparingTo("5000.00");
    assertThat(result.totalAutomaticAmount()).isEqualByComparingTo("5000.00");
    assertThat(result.totalScheduledAmount()).isEqualByComparingTo("10000.00");
    for (int i = 0; i < 10; i++) {
      assertThat(result.installments().get(i).amount()).isEqualByComparingTo("1000.00");
      assertThat(result.installments().get(i).manualAmount()).isEqualTo(i < 5);
    }
  }

  @Test
  void scenarioC_shouldDistributeCustomInitialInstallmentsWithUnequalAutomaticFinalRounding() {
    // Total 10,000.00; first 5 manual @ 1,000.00 = 5,000.00; remaining 3 auto = 5,000.00 / 3
    // 5000 / 3 = 1666.67, 1666.67, 1666.66 -> sum = 5000.00 -> grand total = 10000.00
    List<CustomInstallmentSpec> specs = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      specs.add(manual("1000.00", null));
    }
    for (int i = 0; i < 3; i++) {
      specs.add(auto());
    }

    ScheduleCalculationSummary result =
        service.generateCustomSchedule(new BigDecimal("10000.00"), specs, null, null, null);

    assertThat(result.totalScheduledAmount()).isEqualByComparingTo("10000.00");
    assertThat(result.installments().get(5).amount()).isEqualByComparingTo("1666.67");
    assertThat(result.installments().get(6).amount()).isEqualByComparingTo("1666.67");
    assertThat(result.installments().get(7).amount()).isEqualByComparingTo("1666.66");
    BigDecimal sum =
        result.installments().stream()
            .map(GeneratedInstallment::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertThat(sum).isEqualByComparingTo("10000.00");
  }

  @Test
  void scenarioD_shouldDistributeAutomaticPrecedingInstallmentsWhenFinalOnesAreManual() {
    // 10 installments: first 7 auto, last 3 manual (500, 1000, 1500 = 3000) -> first 7 = 1000 each
    List<CustomInstallmentSpec> specs = new ArrayList<>();
    for (int i = 0; i < 7; i++) {
      specs.add(auto());
    }
    specs.add(manual("500.00", null));
    specs.add(manual("1000.00", null));
    specs.add(manual("1500.00", null));

    ScheduleCalculationSummary result =
        service.generateCustomSchedule(new BigDecimal("10000.00"), specs, null, null, null);

    assertThat(result.totalManualAmount()).isEqualByComparingTo("3000.00");
    assertThat(result.totalAutomaticAmount()).isEqualByComparingTo("7000.00");
    for (int i = 0; i < 7; i++) {
      assertThat(result.installments().get(i).amount()).isEqualByComparingTo("1000.00");
      assertThat(result.installments().get(i).manualAmount()).isFalse();
    }
    assertThat(result.installments().get(7).amount()).isEqualByComparingTo("500.00");
    assertThat(result.installments().get(8).amount()).isEqualByComparingTo("1000.00");
    assertThat(result.installments().get(9).amount()).isEqualByComparingTo("1500.00");
  }

  @Test
  void scenarioE_shouldDistributeMiddleAutomaticInstallmentsWithExactCentAdjustmentOnFinalAuto() {
    // Total 10,000.00; 10 installments:
    // 1 & 2 manual @ 500.00 each (1,000.00)
    // 9 & 10 manual @ 1,500.00 and 2,000.00 (3,500.00)
    // Manual total = 4,500.00; Remaining = 5,500.00 across middle 6 (3..8):
    // 5500 / 6 -> five @ 916.67 (4583.35) + final auto (#8) @ 916.65 = 5500.00
    List<CustomInstallmentSpec> specs =
        List.of(
            manual("500.00", null),
            manual("500.00", null),
            auto(),
            auto(),
            auto(),
            auto(),
            auto(),
            auto(),
            manual("1500.00", null),
            manual("2000.00", null));

    ScheduleCalculationSummary result =
        service.generateCustomSchedule(new BigDecimal("10000.00"), specs, null, null, null);

    assertThat(result.totalManualAmount()).isEqualByComparingTo("4500.00");
    assertThat(result.totalAutomaticAmount()).isEqualByComparingTo("5500.00");
    assertThat(result.totalScheduledAmount()).isEqualByComparingTo("10000.00");
    assertThat(result.installments())
        .extracting(GeneratedInstallment::amount)
        .containsExactly(
            new BigDecimal("500.00"),
            new BigDecimal("500.00"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.67"),
            new BigDecimal("916.65"),
            new BigDecimal("1500.00"),
            new BigDecimal("2000.00"));
  }

  @Test
  void shouldSupportCustomInstallmentsInTheMiddleAndRecalculateOnReturnToAuto() {
    // Middle manual (#3 = 400.00, #4 = 200.00), total = 1000.00, 5 installments
    // Remaining 400.00 across #1, #2, #5 -> 133.33, 133.33, 133.34
    List<CustomInstallmentSpec> withMiddleManual =
        List.of(auto(), auto(), manual("400.00", "Balao"), manual("200.00", null), auto());

    ScheduleCalculationSummary res1 =
        service.generateCustomSchedule(
            new BigDecimal("1000.00"), withMiddleManual, null, null, null);

    assertThat(res1.installments())
        .extracting(GeneratedInstallment::amount)
        .containsExactly(
            new BigDecimal("133.33"),
            new BigDecimal("133.33"),
            new BigDecimal("400.00"),
            new BigDecimal("200.00"),
            new BigDecimal("133.34"));

    // Return #4 back to automatic -> #3 stays 400.00 (never overwritten!), remaining 600 / 4 = 150
    List<CustomInstallmentSpec> returnedToAuto =
        List.of(auto(), auto(), manual("400.00", "Balao"), auto(), auto());

    ScheduleCalculationSummary res2 =
        service.generateCustomSchedule(
            new BigDecimal("1000.00"), returnedToAuto, null, null, null);

    assertThat(res2.installments())
        .extracting(GeneratedInstallment::amount)
        .containsExactly(
            new BigDecimal("150.00"),
            new BigDecimal("150.00"),
            new BigDecimal("400.00"),
            new BigDecimal("150.00"),
            new BigDecimal("150.00"));
  }

  @Test
  void shouldRejectNegativeRemainingBalanceIncompleteAllManualAndNegativeAmounts() {
    // Negative remaining balance (manual sum > total)
    assertThatThrownBy(
            () ->
                service.generateCustomSchedule(
                    new BigDecimal("1000.00"),
                    List.of(manual("600.00", null), manual("500.00", null), auto()),
                    null,
                    null,
                    null))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("exceed the sale total");

    // Incomplete schedule (all manual, sum < total, no auto installments available)
    assertThatThrownBy(
            () ->
                service.generateCustomSchedule(
                    new BigDecimal("1000.00"),
                    List.of(manual("400.00", null), manual("400.00", null)),
                    null,
                    null,
                    null))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("does not match the sale total");

    // Negative manual amount
    assertThatThrownBy(
            () ->
                service.generateCustomSchedule(
                    new BigDecimal("1000.00"),
                    List.of(manual("-50.00", null), auto()),
                    null,
                    null,
                    null))
        .isInstanceOf(BadRequestException.class);

    // Remaining balance too small to allocate at least 0.01 to each auto installment
    assertThatThrownBy(
            () ->
                service.generateCustomSchedule(
                    new BigDecimal("100.00"),
                    List.of(manual("99.99", null), auto(), auto()),
                    null,
                    null,
                    null))
        .isInstanceOf(BadRequestException.class)
        .hasMessageContaining("insufficient");
  }

  private static CustomInstallmentSpec manual(String amount, String desc) {
    return new CustomInstallmentSpec(new BigDecimal(amount), true, null, desc);
  }

  private static CustomInstallmentSpec auto() {
    return new CustomInstallmentSpec(null, false, null, null);
  }
}
