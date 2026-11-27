package br.com.financial.expense;

import java.time.Instant;
import java.util.UUID;

public record ExpenseCategoryResponse(
    UUID id,
    String name,
    String description,
    boolean active,
    Instant createdAt,
    Instant updatedAt) {

  public static ExpenseCategoryResponse from(ExpenseCategoryModel model) {
    return new ExpenseCategoryResponse(
        model.getId(),
        model.getName(),
        model.getDescription(),
        model.isActive(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }
}
