package br.com.financial.reservation.controller;

import br.com.financial.payment.dto.PaymentActionRequest;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.dto.AddReservationInstallmentRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.ReservationSummaryResponse;
import br.com.financial.reservation.dto.UpdateReservationPaymentRequest;
import br.com.financial.reservation.dto.UpdateReservationRequest;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.service.ReservationPdfService;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.sale.service.SaleSummaryPdfService.GeneratedPdf;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reservations")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class ReservationController {

  private final ReservationService reservationService;
  private final ReservationPdfService reservationPdfService;

  @PostMapping
  public ResponseEntity<ReservationResponse> createReservation(
      @Valid @RequestBody CreateReservationRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reservationService.createReservation(request));
  }

  @GetMapping
  public ResponseEntity<List<ReservationResponse>> listReservations(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) ReservationStatus status) {
    return ResponseEntity.ok(reservationService.listReservations(customerId, status));
  }

  @GetMapping("/summary")
  public ResponseEntity<ReservationSummaryResponse> getSummary() {
    return ResponseEntity.ok(reservationService.getSummary());
  }

  @GetMapping("/payments")
  public ResponseEntity<List<ReservationPaymentResponse>> listPayments(
      @RequestParam(required = false) UUID reservationId,
      @RequestParam(required = false) PaymentStatus status,
      @RequestParam(required = false) PaymentMethod paymentMethod) {
    return ResponseEntity.ok(
        reservationService.listPayments(reservationId, status, paymentMethod));
  }

  @GetMapping("/{id}")
  public ResponseEntity<ReservationResponse> getReservation(@PathVariable UUID id) {
    return ResponseEntity.ok(reservationService.getReservation(id));
  }

  @PutMapping("/{id}")
  public ResponseEntity<ReservationResponse> updateReservation(
      @PathVariable UUID id, @Valid @RequestBody UpdateReservationRequest request) {
    return ResponseEntity.ok(reservationService.updateReservation(id, request));
  }

  @PostMapping("/{id}/deliver")
  public ResponseEntity<ReservationResponse> markAsDelivered(@PathVariable UUID id) {
    return ResponseEntity.ok(reservationService.markAsDelivered(id));
  }

  @PostMapping("/{id}/cancel")
  public ResponseEntity<ReservationResponse> cancelReservation(@PathVariable UUID id) {
    return ResponseEntity.ok(reservationService.cancelReservation(id));
  }

  @PostMapping("/{id}/installments")
  public ResponseEntity<ReservationResponse> addInstallment(
      @PathVariable UUID id, @Valid @RequestBody AddReservationInstallmentRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reservationService.addInstallment(id, request));
  }

  @PostMapping("/{id}/payments")
  public ResponseEntity<ReservationPaymentResponse> registerPayment(
      @PathVariable UUID id, @Valid @RequestBody CreateReservationPaymentRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(reservationService.registerPayment(id, request));
  }

  @PutMapping("/{id}/payments/{paymentId}")
  public ResponseEntity<ReservationPaymentResponse> updatePayment(
      @PathVariable UUID id,
      @PathVariable UUID paymentId,
      @Valid @RequestBody UpdateReservationPaymentRequest request) {
    return ResponseEntity.ok(reservationService.updatePayment(id, paymentId, request));
  }

  @PostMapping("/{id}/payments/{paymentId}/cancel")
  public ResponseEntity<ReservationPaymentResponse> cancelPayment(
      @PathVariable UUID id,
      @PathVariable UUID paymentId,
      @Valid @RequestBody(required = false) PaymentActionRequest request) {
    return ResponseEntity.ok(reservationService.cancelPayment(id, paymentId, request));
  }

  @PostMapping("/{id}/payments/{paymentId}/refund")
  public ResponseEntity<ReservationPaymentResponse> refundPayment(
      @PathVariable UUID id,
      @PathVariable UUID paymentId,
      @Valid @RequestBody(required = false) PaymentActionRequest request) {
    return ResponseEntity.ok(reservationService.refundPayment(id, paymentId, request));
  }

  @DeleteMapping("/{id}/payments/{paymentId}")
  public ResponseEntity<Void> deletePayment(
      @PathVariable UUID id, @PathVariable UUID paymentId) {
    reservationService.deletePayment(id, paymentId);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{id}/pdf")
  public ResponseEntity<byte[]> downloadReservationPdf(@PathVariable UUID id) {
    GeneratedPdf pdf = reservationPdfService.generateReservationPdf(id);
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_PDF);
    headers.setContentDisposition(
        ContentDisposition.attachment().filename(pdf.fileName()).build());
    headers.setContentLength(pdf.content().length);
    return new ResponseEntity<>(pdf.content(), headers, HttpStatus.OK);
  }
}
