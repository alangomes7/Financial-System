package br.com.financial.whatsapp.repository;

import br.com.financial.whatsapp.entity.WebhookEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {

  boolean existsByEventKey(String eventKey);

  List<WebhookEvent> findAllByCompanyIdOrderByReceivedAtDesc(UUID companyId);
}
