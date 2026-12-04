package br.com.financial.notification;

import jakarta.validation.constraints.*;

public record ReminderRuleRequest(
    @NotBlank @Size(max = 120) String name,
    @Min(-365) @Max(365) int dayOffset,
    @NotNull ReminderEventType eventType,
    @NotNull NotificationChannel channel,
    boolean enabled) {}
