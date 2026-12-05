package br.com.financial.notification;

import br.com.financial.sale.ReceivableStatus;
import br.com.financial.sale.SaleStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReminderComposeContextResponse(
    UUID customerId,
    String customerName,
    String customerPhone,
    String normalizedWhatsAppPhone,
    String companyName,
    UUID saleId,
    LocalDate saleDate,
    String saleTotalAmount,
    String saleAllocatedAmount,
    String saleOutstandingAmount,
    SaleStatus saleStatus,
    UUID receivableId,
    Integer installmentNumber,
    Integer installmentCount,
    String installmentAmount,
    String installmentPaidAmount,
    String installmentOutstandingAmount,
    LocalDate installmentDueDate,
    List<InstallmentOption> openInstallments,
    String suggestedMessage,
    boolean whatsappConfigured,
    long maxAttachmentSizeBytes,
    int maxAttachmentsPerReminder) {

  public record InstallmentOption(
      UUID id,
      int installmentNumber,
      int installmentCount,
      LocalDate dueDate,
      String originalAmount,
      String allocatedAmount,
      String outstandingAmount,
      ReceivableStatus status,
      boolean overdue) {}
}
