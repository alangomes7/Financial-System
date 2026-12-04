package br.com.financial.negotiation;

import br.com.financial.customer.*;
import br.com.financial.sale.*;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NegotiationService {
  private final NegotiationRepository negotiations;
  private final NegotiationInteractionRepository interactions;
  private final NegotiationAttachmentRepository attachments;
  private final CustomerRepository customers;
  private final AccountReceivableRepository receivables;

  public NegotiationService(
      NegotiationRepository n,
      NegotiationInteractionRepository i,
      NegotiationAttachmentRepository a,
      CustomerRepository c,
      AccountReceivableRepository r) {
    negotiations = n;
    interactions = i;
    attachments = a;
    customers = c;
    receivables = r;
  }

  @Transactional(readOnly = true)
  public Page<NegotiationResponse> search(
      UUID companyId,
      UUID customerId,
      UUID receivableId,
      NegotiationStatus status,
      Boolean pending,
      Boolean overdue,
      Pageable pageable) {
    return negotiations
        .search(
            companyId,
            customerId,
            receivableId,
            status,
            pending,
            overdue,
            LocalDate.now(ZoneId.of("America/Sao_Paulo")),
            pageable)
        .map(n -> response(companyId, n));
  }

  @Transactional(readOnly = true)
  public NegotiationResponse get(UUID companyId, UUID id) {
    return response(companyId, find(companyId, id));
  }

  @Transactional
  public NegotiationResponse create(UUID companyId, NegotiationRequest r, UUID actor) {
    NegotiationModel n = new NegotiationModel();
    n.setCompanyId(companyId);
    n.setCustomer(
        customers
            .findByIdAndCompanyId(r.customerId(), companyId)
            .orElseThrow(
                () ->
                    new ResourceNotFoundException(
                        "Customer not found with ID: " + r.customerId())));
    n.setReceivable(
        r.receivableId() == null
            ? null
            : receivables
                .findWithSaleAndCustomerByIdAndCompanyId(r.receivableId(), companyId)
                .orElseThrow(
                    () ->
                        new ResourceNotFoundException(
                            "Receivable not found with ID: " + r.receivableId())));
    n.setResponsibleName(r.responsibleName().trim());
    n.setStatus(r.status() == null ? NegotiationStatus.OPEN : r.status());
    n.setOutcome(r.outcome());
    n.setNextFollowUpDate(r.nextFollowUpDate());
    n.setCreatedBy(actor);
    return response(companyId, negotiations.save(n));
  }

  @Transactional
  public NegotiationResponse addInteraction(
      UUID companyId, UUID id, InteractionRequest r, UUID actor) {
    NegotiationModel n = find(companyId, id);
    NegotiationInteractionModel i = new NegotiationInteractionModel();
    i.setCompanyId(companyId);
    i.setNegotiation(n);
    i.setOccurredAt(r.occurredAt() == null ? Instant.now() : r.occurredAt());
    i.setNote(r.note().trim());
    i.setOutcome(r.outcome());
    String responsible =
        r.responsibleName() == null || r.responsibleName().isBlank()
            ? n.getResponsibleName()
            : r.responsibleName().trim();
    i.setResponsibleName(responsible);
    interactions.save(i);
    return response(companyId, n);
  }

  @Transactional
  public NegotiationResponse addAttachment(
      UUID companyId, UUID id, AttachmentRequest r, UUID actor) {
    NegotiationModel n = find(companyId, id);
    String storageKey = r.storageKey().trim();
    if (storageKey.isBlank()
        || storageKey.contains("..")
        || storageKey.contains("/")
        || storageKey.contains("\\")) {
      throw new InvalidRequestException("Invalid attachment storage key");
    }
    NegotiationAttachmentModel a = new NegotiationAttachmentModel();
    a.setCompanyId(companyId);
    a.setNegotiation(n);
    a.setFileName(r.fileName().trim());
    a.setContentType(r.contentType().trim());
    a.setStorageKey(storageKey);
    a.setUploadedBy(actor);
    attachments.save(a);
    return response(companyId, n);
  }

  private NegotiationModel find(UUID companyId, UUID id) {
    return negotiations
        .findWithDetailsByIdAndCompanyId(id, companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Negotiation not found with ID: " + id));
  }

  private NegotiationResponse response(UUID companyId, NegotiationModel n) {
    LocalDate today = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    boolean active =
        n.getStatus() == NegotiationStatus.OPEN || n.getStatus() == NegotiationStatus.AGREED;
    boolean overdue =
        active && n.getNextFollowUpDate() != null && n.getNextFollowUpDate().isBefore(today);
    boolean pending =
        active && n.getNextFollowUpDate() != null && !n.getNextFollowUpDate().isBefore(today);
    return new NegotiationResponse(
        n.getId(),
        n.getCustomer().getId(),
        n.getCustomer().getColaborador(),
        n.getReceivable() == null ? null : n.getReceivable().getId(),
        n.getResponsibleName(),
        n.getStatus(),
        n.getOutcome(),
        n.getNextFollowUpDate(),
        pending,
        overdue,
        interactions
            .findByCompanyIdAndNegotiationIdOrderByOccurredAtAscCreatedAtAsc(companyId, n.getId())
            .stream()
            .map(
                i ->
                    new NegotiationResponse.InteractionResponse(
                        i.getId(),
                        i.getOccurredAt(),
                        i.getNote(),
                        i.getOutcome(),
                        i.getResponsibleName()))
            .toList(),
        attachments
            .findByCompanyIdAndNegotiationIdOrderByCreatedAtDesc(companyId, n.getId())
            .stream()
            .map(
                a ->
                    new NegotiationResponse.AttachmentResponse(
                        a.getId(),
                        a.getFileName(),
                        a.getContentType(),
                        a.getUploadedBy(),
                        a.getCreatedAt()))
            .toList(),
        n.getCreatedAt(),
        n.getUpdatedAt());
  }
}
