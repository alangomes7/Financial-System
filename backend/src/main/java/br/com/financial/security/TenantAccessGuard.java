package br.com.financial.security;

import br.com.financial.common.exception.ForbiddenException;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class TenantAccessGuard {

  public UUID requireTenantId() {
    return TenantContext.requireCurrentCompanyId();
  }

  public void assertCompanyOwnership(UUID resourceCompanyId) {
    UUID currentTenantId = requireTenantId();
    if (resourceCompanyId == null || !currentTenantId.equals(resourceCompanyId)) {
      throw new ForbiddenException("Access to another company's resource is forbidden");
    }
  }
}
