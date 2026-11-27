package br.com.financial.sale;

import java.time.LocalDate;
import java.util.UUID;

public record InstallmentScheduleResponse(
    UUID id, int installmentNumber, int installmentCount, LocalDate dueDate, String amount) {}
