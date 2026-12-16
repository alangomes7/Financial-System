package br.com.financial.security;

import br.com.financial.common.exception.TenantContextMissingException;
import java.util.Optional;
import java.util.UUID;

public final class TenantContext {

  private static final ThreadLocal<UUID> CURRENT_COMPANY_ID = new ThreadLocal<>();

  private TenantContext() {}

  public static void setCurrentCompanyId(UUID companyId) {
    if (companyId == null) {
      CURRENT_COMPANY_ID.remove();
    } else {
      CURRENT_COMPANY_ID.set(companyId);
    }
  }

  public static Optional<UUID> getCurrentCompanyId() {
    return Optional.ofNullable(CURRENT_COMPANY_ID.get());
  }

  public static UUID requireCurrentCompanyId() {
    UUID companyId = CURRENT_COMPANY_ID.get();
    if (companyId == null) {
      throw new TenantContextMissingException("Tenant context is not available for this request");
    }
    return companyId;
  }

  public static void clear() {
    CURRENT_COMPANY_ID.remove();
  }
}
