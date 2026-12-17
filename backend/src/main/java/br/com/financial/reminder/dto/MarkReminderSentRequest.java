package br.com.financial.reminder.dto;

import jakarta.validation.constraints.Size;

public record MarkReminderSentRequest(
    @Size(max = 1000, message = "Notes cannot exceed 1000 characters") String notes) {}
