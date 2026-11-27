package br.com.financial.sale;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocationModel, UUID> {

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByReceivableIdOrderByCreatedAtDesc(UUID receivableId);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByReceivableSaleIdOrderByCreatedAtDesc(UUID saleId);

  @EntityGraph(attributePaths = {"payment"})
  List<PaymentAllocationModel> findByPayableIdOrderByCreatedAtDesc(UUID payableId);

  @EntityGraph(attributePaths = {"payment"})
  List<PaymentAllocationModel> findByPayableIdInOrderByCreatedAtDesc(List<UUID> payableIds);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByPaymentIdInOrderByCreatedAtAsc(List<UUID> paymentIds);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findAllByPaymentStatus(PaymentStatus status);
}
