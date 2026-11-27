package br.com.financial.audit;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

  private final AuditEventRepository auditEventRepository;

  public AuditService(AuditEventRepository auditEventRepository) {
    this.auditEventRepository = auditEventRepository;
  }

  @Transactional
  public void record(UUID actorId, AuditAction action, String resourceType, UUID resourceId) {
    auditEventRepository.save(
        new AuditEventModel(actorId, action, resourceType, resourceId, Instant.now()));
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailedLogin() {
    record(null, AuditAction.AUTH_LOGIN_FAILED, "AUTH_SESSION", null);
  }
}
