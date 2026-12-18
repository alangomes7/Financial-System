package br.com.financial.installment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.installment.service.InstallmentCalculationService;
import br.com.financial.installment.service.InstallmentCalculationService.GeneratedInstallment;
import java.math.BigDecimal;
import java.time.LocalDate;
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
            () -> service.generateSchedule(new BigDecimal("10.00"), 2, dueDate, null, 29))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(
            () -> service.recalculateMonthlyDueDates(2, dueDate, 31))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void shouldPreserveSelectedPaymentDayAcrossMonthsYearsAndLeapYears() {
    // Example from spec: day 15 starting 15/01/2027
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

    // Day 27 across non-leap February and year rollover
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

    // Day 28 across leap-year February 2028
    List<GeneratedInstallment> day28 =
        service.generateSchedule(
            new BigDecimal("300.00"), 3, LocalDate.of(2028, 1, 28), null, 28);
    assertThat(day28)
        .extracting(GeneratedInstallment::dueDate)
        .containsExactly(
            LocalDate.of(2028, 1, 28),
            LocalDate.of(2028, 2, 28),
            LocalDate.of(2028, 3, 28));

    // Day 1 across 14 months and year boundary
    List<LocalDate> recalculated =
        service.recalculateMonthlyDueDates(14, LocalDate.of(2026, 12, 1), 1);
    assertThat(recalculated).hasSize(14);
    assertThat(recalculated.getFirst()).isEqualTo(LocalDate.of(2026, 12, 1));
    assertThat(recalculated.get(2)).isEqualTo(LocalDate.of(2027, 2, 1));
    assertThat(recalculated.getLast()).isEqualTo(LocalDate.of(2028, 1, 1));
  }
}
