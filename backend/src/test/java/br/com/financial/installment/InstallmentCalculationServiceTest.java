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
  }
}
