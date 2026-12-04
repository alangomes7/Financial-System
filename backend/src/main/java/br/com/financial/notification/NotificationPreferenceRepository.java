package br.com.financial.notification;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferenceRepository
    extends JpaRepository<NotificationPreferenceModel, UUID> {
  Optional<NotificationPreferenceModel> findByCompanyIdAndCustomerId(
      UUID companyId, UUID customerId);
}
