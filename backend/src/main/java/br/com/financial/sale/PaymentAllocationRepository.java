package br.com.financial.sale;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocationModel, UUID> {

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByCompanyIdAndReceivableIdOrderByCreatedAtDesc(
      UUID companyId, UUID receivableId);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByCompanyIdAndReceivableSaleIdOrderByCreatedAtDesc(
      UUID companyId, UUID saleId);

  @EntityGraph(attributePaths = {"payment"})
  List<PaymentAllocationModel> findByCompanyIdAndPayableIdOrderByCreatedAtDesc(
      UUID companyId, UUID payableId);

  @EntityGraph(attributePaths = {"payment"})
  List<PaymentAllocationModel> findByCompanyIdAndPayableIdInOrderByCreatedAtDesc(
      UUID companyId, List<UUID> payableIds);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByCompanyIdAndPaymentIdOrderByCreatedAtAsc(
      UUID companyId, UUID paymentId);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findByCompanyIdAndPaymentIdInOrderByCreatedAtAsc(
      UUID companyId, List<UUID> paymentIds);

  @EntityGraph(attributePaths = {"payment", "receivable"})
  List<PaymentAllocationModel> findAllByCompanyIdAndPaymentStatus(
      UUID companyId, PaymentStatus status);
}
