package br.com.financial.payroll;

import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PayrollStatementService {
  private final PayrollRecipientRepository recipients;
  private final PayrollPeriodRepository periods;
  private final PayrollStatementHistoryRepository history;

  public PayrollStatementService(
      PayrollRecipientRepository recipients,
      PayrollPeriodRepository periods,
      PayrollStatementHistoryRepository history) {
    this.recipients = recipients;
    this.periods = periods;
    this.history = history;
  }

  @Transactional
  public PayrollRecipientModel createRecipient(
      UUID companyId, PayrollRecipientRequest request, UUID actor) {
    return recipients.save(
        new PayrollRecipientModel(
            companyId,
            request.name().trim(),
            request.document(),
            request.contact(),
            request.notes(),
            actor));
  }

  @Transactional
  public PayrollPeriodResponse createPeriod(
      UUID companyId, PayrollPeriodRequest request, UUID actor) {
    if (request.periodEnd().isBefore(request.periodStart()))
      throw new IllegalArgumentException("periodEnd must not precede periodStart");
    var recipient =
        recipients
            .findByIdAndCompanyId(request.recipientId(), companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payroll recipient not found"));
    var period =
        periods.save(
            new PayrollPeriodModel(
                companyId,
                recipient,
                request.periodStart(),
                request.periodEnd(),
                request.paymentDate(),
                request.grossAmount(),
                request.additionsAmount(),
                request.deductionsAmount(),
                request.description(),
                actor));
    history.save(
        new PayrollStatementHistoryModel(
            companyId,
            period.getId(),
            PayrollStatementAction.CREATED,
            actor,
            "Internal payment statement created"));
    return PayrollPeriodResponse.from(period);
  }

  @Transactional(readOnly = true)
  public Page<PayrollPeriodResponse> list(
      UUID companyId, LocalDate from, LocalDate to, Pageable pageable) {
    var start = from == null ? LocalDate.of(1900, 1, 1) : from;
    var end = to == null ? LocalDate.of(2999, 12, 31) : to;
    return periods
        .findByCompanyIdAndPeriodStartGreaterThanEqualAndPeriodEndLessThanEqual(
            companyId, start, end, pageable)
        .map(PayrollPeriodResponse::from);
  }

  @Transactional
  public PayrollPeriodResponse correct(
      UUID companyId, UUID id, PayrollPeriodRequest request, UUID actor) {
    if (request.periodEnd().isBefore(request.periodStart()))
      throw new IllegalArgumentException("periodEnd must not precede periodStart");
    var period =
        periods
            .findWithRecipientByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payroll statement not found"));
    period.correct(
        request.periodStart(),
        request.periodEnd(),
        request.paymentDate(),
        request.grossAmount(),
        request.additionsAmount(),
        request.deductionsAmount(),
        request.description(),
        actor);
    history.save(
        new PayrollStatementHistoryModel(
            companyId,
            id,
            PayrollStatementAction.CORRECTED,
            actor,
            "Statement corrected; previous values remain in audit history"));
    return PayrollPeriodResponse.from(periods.save(period));
  }

  @Transactional
  public byte[] pdf(UUID companyId, UUID id, UUID actor) {
    var p =
        periods
            .findWithRecipientByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Payroll statement not found"));
    history.save(
        new PayrollStatementHistoryModel(
            companyId, id, PayrollStatementAction.PDF_GENERATED, actor, "PDF generated"));
    String text =
        "INTERNAL PAYMENT STATEMENT\nRecipient: "
            + p.getRecipient().getName()
            + "\nPeriod: "
            + p.getPeriodStart()
            + " to "
            + p.getPeriodEnd()
            + "\nGross: "
            + p.getGrossAmount()
            + "\nAdditions: "
            + p.getAdditionsAmount()
            + "\nDeductions: "
            + p.getDeductionsAmount()
            + "\nNet: "
            + p.getNetAmount()
            + "\n\nThis document is for internal payment records only. It is not a Brazilian payroll calculation or statutory compliance document.";
    return SimplePdf.document(text);
  }
}
