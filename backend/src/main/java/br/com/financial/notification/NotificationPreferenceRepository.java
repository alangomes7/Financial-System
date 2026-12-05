package br.com.financial.notification;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferenceRepository
    extends JpaRepository<NotificationPreferenceModel, UUID> {
  Optional<NotificationPreferenceModel> findByCompanyIdAndCustomerId(
      UUID companyId, UUID customerId);

  @org.springframework.data.jpa.repository.Query(
      "SELECT p FROM NotificationPreferenceModel p WHERE p.companyId = :companyId AND p.customer.id = :customerId")
  Optional<NotificationPreferenceModel> findScopedByCompanyIdAndCustomerId(
      @org.springframework.data.repository.query.Param("companyId") UUID companyId,
      @org.springframework.data.repository.query.Param("customerId") UUID customerId);
}
