package br.com.financial.notification;

import jakarta.validation.constraints.*;
import java.util.UUID;

public record ManualReminderRequest(
    @NotNull UUID receivableId,
    @NotNull NotificationChannel channel,
    @Size(max = 2000) String message) {}
