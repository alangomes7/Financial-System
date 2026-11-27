package br.com.financial.expense;

import java.time.Instant;
import java.util.UUID;

public record ExpenseAttachmentResponse(
    UUID id,
    UUID expenseId,
    String originalFilename,
    String contentType,
    long fileSize,
    UUID uploadedBy,
    Instant createdAt) {

  public static ExpenseAttachmentResponse from(ExpenseAttachmentModel model) {
    return new ExpenseAttachmentResponse(
        model.getId(),
        model.getExpense().getId(),
        model.getOriginalFilename(),
        model.getContentType(),
        model.getFileSize(),
        model.getUploadedBy(),
        model.getCreatedAt());
  }
}
