package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class SystemAdminBootstrapServiceTest {

  private final AuthAccountRepository authAccountRepository = mock(AuthAccountRepository.class);
  private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
  private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

  private final SystemAdminBootstrapService service =
      new SystemAdminBootstrapService(
          authAccountRepository, refreshTokenRepository, passwordEncoder);

  @Test
  void bootstrapsInitialAdminOnlyWhenNoSystemAdminExists() {
    when(authAccountRepository.countByAccountType(AccountType.SYSTEM_ADMINISTRATOR)).thenReturn(0L);
    when(authAccountRepository.findByEmailIgnoreCase("admin@financial.com"))
        .thenReturn(Optional.empty());
    when(passwordEncoder.encode(
            argThat(cs -> cs != null && "StrongAdminPass123!".contentEquals(cs))))
        .thenReturn("encoded-pass");
    when(authAccountRepository.save(any(AuthAccountModel.class)))
        .thenAnswer(inv -> inv.getArgument(0));

    boolean created =
        service.bootstrapInitialFromEnvIfEmpty(
            "Admin@Financial.com", "Platform Admin", "StrongAdminPass123!".toCharArray());

    assertThat(created).isTrue();
    verify(authAccountRepository).save(any(AuthAccountModel.class));

    when(authAccountRepository.countByAccountType(AccountType.SYSTEM_ADMINISTRATOR)).thenReturn(1L);
    boolean secondRun =
        service.bootstrapInitialFromEnvIfEmpty(
            "admin@financial.com", "Platform Admin", "StrongAdminPass123!".toCharArray());
    assertThat(secondRun).isFalse();
  }

  @Test
  void upsertsExistingSystemAdminAndRevokesActiveTokens() {
    UUID adminId = UUID.randomUUID();
    AuthAccountModel existing =
        new AuthAccountModel(
            AccountType.SYSTEM_ADMINISTRATOR,
            null,
            "Old Name",
            "admin@financial.com",
            "old-hash",
            false);
    ReflectionTestUtils.setField(existing, "id", adminId);

    when(authAccountRepository.findByEmailIgnoreCase("admin@financial.com"))
        .thenReturn(Optional.of(existing));
    when(passwordEncoder.encode(
            argThat(cs -> cs != null && "NewStrongAdmin123!".contentEquals(cs))))
        .thenReturn("new-hash");
    when(authAccountRepository.save(existing)).thenReturn(existing);

    AuthAccountModel updated =
        service.upsertSystemAdmin(
            "admin@financial.com", "New Admin", "NewStrongAdmin123!".toCharArray());

    assertThat(updated.getDisplayName()).isEqualTo("New Admin");
    assertThat(updated.getPasswordHash()).isEqualTo("new-hash");
    assertThat(updated.isActive()).isTrue();
    verify(refreshTokenRepository)
        .revokeActiveTokensForAccount(eq(adminId), any(LocalDateTime.class));
  }

  @Test
  void rejectsPromotingCompanyEmailOrShortPasswords() {
    AuthAccountModel companyAccount =
        new AuthAccountModel(
            AccountType.COMPANY, UUID.randomUUID(), "Acme", "acme@example.com", "hash", true);
    when(authAccountRepository.findByEmailIgnoreCase("acme@example.com"))
        .thenReturn(Optional.of(companyAccount));
    when(passwordEncoder.encode(
            argThat(cs -> cs != null && "StrongAdminPass123!".contentEquals(cs))))
        .thenReturn("encoded-pass");

    assertThatThrownBy(
            () ->
                service.upsertSystemAdmin(
                    "acme@example.com", "Admin", "StrongAdminPass123!".toCharArray()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("COMPANY account");

    assertThatThrownBy(
            () -> service.upsertSystemAdmin("admin@financial.com", "Admin", "short".toCharArray()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("between 12 and 256");

    verify(authAccountRepository, never()).save(any());
  }

  @Test
  void verifiesProductionSafetyAgainstLegacyDevAccount() {
    AuthAccountModel dev =
        new AuthAccountModel(
            AccountType.SYSTEM_ADMINISTRATOR, null, "Dev", "dev@financial.com", "hash", true);
    when(authAccountRepository.findByEmailIgnoreCase("dev@financial.com"))
        .thenReturn(Optional.of(dev));

    assertThatThrownBy(service::verifyProductionSafety)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("dev@financial.com");

    dev.setActive(false);
    service.verifyProductionSafety();
  }
}
