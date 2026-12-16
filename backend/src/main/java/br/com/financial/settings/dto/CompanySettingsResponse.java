package br.com.financial.settings.dto;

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
    Instant createdAt,
    Instant updatedAt) {}
