package br.com.financial.audit;

import br.com.financial.auth.AccountType;
import br.com.financial.auth.AuthenticatedPrincipal;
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
  public void record(
      UUID companyId,
      UUID actorId,
      AccountType actorType,
      AuditAction action,
      String resourceType,
      UUID resourceId) {
    auditEventRepository.save(
        new AuditEventModel(
            companyId, actorId, actorType, action, resourceType, resourceId, Instant.now()));
  }

  @Transactional
  public void recordCompanyAction(
      AuthenticatedPrincipal principal, AuditAction action, String resourceType, UUID resourceId) {
    record(
        principal.companyId(),
        principal.accountId(),
        principal.accountType(),
        action,
        resourceType,
        resourceId);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailedLogin() {
    record(null, null, null, AuditAction.AUTH_LOGIN_FAILED, "AUTH_SESSION", null);
  }
}
