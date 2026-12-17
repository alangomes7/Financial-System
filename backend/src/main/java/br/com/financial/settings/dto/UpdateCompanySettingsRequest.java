package br.com.financial.settings.dto;

import br.com.financial.notification.entity.NotificationChannel;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateCompanySettingsRequest(
    @NotNull(message = "automaticRemindersEnabled is required") Boolean automaticRemindersEnabled,
    @NotNull @Min(value = 0, message = "reminderDaysBefore cannot be negative")
        Integer reminderDaysBefore,
    @NotNull @Min(value = 0, message = "reminderDaysAfter cannot be negative")
        Integer reminderDaysAfter,
    @NotNull @Min(value = 1, message = "maxRemindersPerInstallment must be at least 1")
        Integer maxRemindersPerInstallment,
    @NotNull @Min(value = 1, message = "minimumReminderIntervalDays must be at least 1")
        Integer minimumReminderIntervalDays,
    @NotBlank(message = "Timezone is required") @Size(max = 64) String timezone,
    NotificationChannel defaultReminderChannel) {

  public UpdateCompanySettingsRequest(
      Boolean automaticRemindersEnabled,
      Integer reminderDaysBefore,
      Integer reminderDaysAfter,
      Integer maxRemindersPerInstallment,
      Integer minimumReminderIntervalDays,
      String timezone) {
    this(
        automaticRemindersEnabled,
        reminderDaysBefore,
        reminderDaysAfter,
        maxRemindersPerInstallment,
        minimumReminderIntervalDays,
        timezone,
        null);
  }
}
