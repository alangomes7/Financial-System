package br.com.financial.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.ForbiddenException;
import br.com.financial.common.exception.TenantContextMissingException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantContextAndGuardTest {

  private final TenantAccessGuard guard = new TenantAccessGuard();

  @AfterEach
  void cleanUp() {
    TenantContext.clear();
  }

  @Test
  void shouldManageTenantContextLifecycle() {
    assertThat(TenantContext.getCurrentCompanyId()).isEmpty();
    assertThatThrownBy(TenantContext::requireCurrentCompanyId)
        .isInstanceOf(TenantContextMissingException.class);

    UUID companyId = UUID.randomUUID();
    TenantContext.setCurrentCompanyId(companyId);

    assertThat(TenantContext.getCurrentCompanyId()).contains(companyId);
    assertThat(TenantContext.requireCurrentCompanyId()).isEqualTo(companyId);

    TenantContext.clear();
    assertThat(TenantContext.getCurrentCompanyId()).isEmpty();
  }

  @Test
  void shouldEnforceCompanyOwnershipInGuard() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    TenantContext.setCurrentCompanyId(companyA);

    assertThat(guard.requireTenantId()).isEqualTo(companyA);
    guard.assertCompanyOwnership(companyA);

    assertThatThrownBy(() -> guard.assertCompanyOwnership(companyB))
        .isInstanceOf(ForbiddenException.class);
    assertThatThrownBy(() -> guard.assertCompanyOwnership(null))
        .isInstanceOf(ForbiddenException.class);
  }
}
