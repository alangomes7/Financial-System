package br.com.financial.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.company.repository.CompanyAccountRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapConfigTest {

  private final SystemAdminRepository systemAdminRepository = mock(SystemAdminRepository.class);
  private final CompanyAccountRepository companyAccountRepository =
      mock(CompanyAccountRepository.class);
  private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

  @Test
  void shouldSkipWhenDisabled() throws Exception {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(false);
    props.setEmail("dev@financial.com");
    props.setPassword("DevAdmin123!");

    runBootstrap(props);

    verifyNoInteractions(systemAdminRepository, companyAccountRepository, passwordEncoder);
  }

  @Test
  void shouldSkipWhenEmailOrPasswordIsBlank() throws Exception {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setEmail("   ");
    props.setPassword("DevAdmin123!");

    runBootstrap(props);

    props.setEmail("dev@financial.com");
    props.setPassword("");

    runBootstrap(props);

    verifyNoInteractions(systemAdminRepository, companyAccountRepository, passwordEncoder);
  }

  @Test
  void shouldCreateNormalizedAdminWhenEnabledAndNotPresent() throws Exception {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setName("  Developer Admin  ");
    props.setEmail("  DEV@Financial.com ");
    props.setPassword("DevAdmin123!");

    when(systemAdminRepository.existsByEmailIgnoreCase("dev@financial.com")).thenReturn(false);
    when(companyAccountRepository.existsByEmailIgnoreCase("dev@financial.com")).thenReturn(false);
    when(passwordEncoder.encode("DevAdmin123!")).thenReturn("encoded-hash");

    runBootstrap(props);

    ArgumentCaptor<SystemAdmin> captor = ArgumentCaptor.forClass(SystemAdmin.class);
    verify(systemAdminRepository).save(captor.capture());
    SystemAdmin saved = captor.getValue();
    assertThat(saved.getName()).isEqualTo("Developer Admin");
    assertThat(saved.getEmail()).isEqualTo("dev@financial.com");
    assertThat(saved.getPasswordHash()).isEqualTo("encoded-hash");
    assertThat(saved.isEnabled()).isTrue();
  }

  @Test
  void shouldBeIdempotentWhenAdminAlreadyExists() throws Exception {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setEmail("dev@financial.com");
    props.setPassword("DevAdmin123!");

    when(systemAdminRepository.existsByEmailIgnoreCase("dev@financial.com")).thenReturn(true);

    runBootstrap(props);

    verify(systemAdminRepository, never()).save(any());
    verifyNoInteractions(companyAccountRepository, passwordEncoder);
  }

  @Test
  void shouldSkipWhenEmailConflictsWithExistingCompanyAccount() throws Exception {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setEmail("owner@company.com");
    props.setPassword("DevAdmin123!");

    when(systemAdminRepository.existsByEmailIgnoreCase("owner@company.com")).thenReturn(false);
    when(companyAccountRepository.existsByEmailIgnoreCase("owner@company.com")).thenReturn(true);

    runBootstrap(props);

    verify(systemAdminRepository, never()).save(any());
    verifyNoInteractions(passwordEncoder);
  }

  @Test
  void shouldBeIdempotentWhenConcurrentStartupCreatesAdminFirst() throws Exception {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setEmail("superadmin@example.com");
    props.setPassword("InitialPass123!");

    when(systemAdminRepository.existsByEmailIgnoreCase("superadmin@example.com"))
        .thenReturn(false, true);
    when(companyAccountRepository.existsByEmailIgnoreCase("superadmin@example.com"))
        .thenReturn(false);
    when(passwordEncoder.encode("InitialPass123!")).thenReturn("encoded-hash");
    when(systemAdminRepository.save(any(SystemAdmin.class)))
        .thenThrow(new DataIntegrityViolationException("duplicate key"));

    runBootstrap(props);

    verify(systemAdminRepository).save(any(SystemAdmin.class));
  }

  @Test
  void shouldRethrowDataIntegrityViolationWhenAdminStillMissing() {
    AdminBootstrapProperties props = new AdminBootstrapProperties();
    props.setEnabled(true);
    props.setEmail("superadmin@example.com");
    props.setPassword("InitialPass123!");

    when(systemAdminRepository.existsByEmailIgnoreCase("superadmin@example.com"))
        .thenReturn(false, false);
    when(companyAccountRepository.existsByEmailIgnoreCase("superadmin@example.com"))
        .thenReturn(false);
    when(passwordEncoder.encode("InitialPass123!")).thenReturn("encoded-hash");
    when(systemAdminRepository.save(any(SystemAdmin.class)))
        .thenThrow(new DataIntegrityViolationException("unrelated constraint"));

    assertThatThrownBy(() -> runBootstrap(props))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void runBootstrap(AdminBootstrapProperties props) throws Exception {
    AdminBootstrapConfig config =
        new AdminBootstrapConfig(props, systemAdminRepository, companyAccountRepository, passwordEncoder);
    config.bootstrapSystemAdmin().run(new DefaultApplicationArguments());
  }
}
