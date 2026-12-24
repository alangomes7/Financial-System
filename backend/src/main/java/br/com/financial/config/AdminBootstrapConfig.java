package br.com.financial.config;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.company.repository.CompanyAccountRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.StringUtils;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class AdminBootstrapConfig {

  private final AdminBootstrapProperties properties;
  private final SystemAdminRepository systemAdminRepository;
  private final CompanyAccountRepository companyAccountRepository;
  private final PasswordEncoder passwordEncoder;

  @Bean
  public ApplicationRunner bootstrapSystemAdmin() {
    return args -> {
      if (!properties.isEnabled()) {
        return;
      }
      if (!StringUtils.hasText(properties.getEmail())
          || !StringUtils.hasText(properties.getPassword())) {
        log.warn("Admin bootstrap is enabled but email or password is blank; skipping.");
        return;
      }
      String normalizedEmail = properties.getEmail().trim().toLowerCase(Locale.ROOT);
      if (systemAdminRepository.count() > 0
          || systemAdminRepository.existsByEmailIgnoreCase(normalizedEmail)) {
        return;
      }
      if (companyAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
        log.warn(
            "Admin bootstrap email {} conflicts with an existing company account; skipping.",
            normalizedEmail);
        return;
      }
      SystemAdmin admin = new SystemAdmin();
      admin.setName(
          StringUtils.hasText(properties.getName())
              ? properties.getName().trim()
              : "System Administrator");
      admin.setEmail(normalizedEmail);
      admin.setPasswordHash(passwordEncoder.encode(properties.getPassword()));
      admin.setEnabled(true);
      try {
        systemAdminRepository.save(admin);
        log.info("Bootstrapped initial system administrator account: {}", normalizedEmail);
      } catch (DataIntegrityViolationException ex) {
        if (systemAdminRepository.existsByEmailIgnoreCase(normalizedEmail)) {
          log.info(
              "System administrator account {} was already created concurrently; skipping.",
              normalizedEmail);
          return;
        }
        throw ex;
      }
    };
  }
}
