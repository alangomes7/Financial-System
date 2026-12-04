package br.com.financial.negotiation;

import java.time.*;
import java.util.*;

public record NegotiationResponse(
    UUID id,
    UUID customerId,
    String customerName,
    UUID receivableId,
    String responsibleName,
    NegotiationStatus status,
    String outcome,
    LocalDate nextFollowUpDate,
    boolean pendingFollowUp,
    boolean overdue,
    List<InteractionResponse> interactions,
    List<AttachmentResponse> attachments,
    Instant createdAt,
    Instant updatedAt) {
  public record InteractionResponse(
      UUID id, Instant occurredAt, String note, String outcome, String responsibleName) {}

  public record AttachmentResponse(
      UUID id, String fileName, String contentType, UUID uploadedBy, Instant createdAt) {}
}
