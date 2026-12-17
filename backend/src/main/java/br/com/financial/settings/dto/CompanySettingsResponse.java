package br.com.financial.settings.dto;

import br.com.financial.notification.entity.NotificationChannel;
import java.time.Instant;
import java.util.UUID;

public record CompanySettingsResponse(
    UUID id,
    UUID companyId,
    boolean automaticRemindersEnabled,
    Integer reminderDaysBefore,
    Integer reminderDaysAfter,
    Integer maxRemindersPerInstallment,
    Integer minimumReminderIntervalDays,
    String timezone,
    NotificationChannel defaultReminderChannel,
    Instant createdAt,
    Instant updatedAt) {}
