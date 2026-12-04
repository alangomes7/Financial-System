package br.com.financial.auth;

import java.io.Console;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class SystemAdminBootstrapRunner {

  private static final Logger logger = LoggerFactory.getLogger(SystemAdminBootstrapRunner.class);

  @Bean
  @ConditionalOnProperty(name = "app.bootstrap.system-admin", havingValue = "true")
  public ApplicationRunner interactiveSystemAdminBootstrapRunner(
      SystemAdminBootstrapService bootstrapService) {
    return (ApplicationArguments args) -> {
      Console console = System.console();
      if (console == null) {
        throw new IllegalStateException(
            "System administrator bootstrap requires an interactive terminal");
      }

      String email = console.readLine("System administrator email: ");
      String displayName = console.readLine("System administrator display name: ");
      char[] password = console.readPassword("Password (12-256 characters): ");
      char[] confirmation = console.readPassword("Confirm password: ");
      try {
        if (password == null || confirmation == null) {
          throw new IllegalStateException("Password input was cancelled");
        }
        if (!Arrays.equals(password, confirmation)) {
          throw new IllegalArgumentException("Passwords do not match");
        }
        AuthAccountModel saved = bootstrapService.upsertSystemAdmin(email, displayName, password);
        console.printf("System administrator account ready: %s%n", saved.getEmail());
      } finally {
        if (password != null) {
          Arrays.fill(password, '\0');
        }
        if (confirmation != null) {
          Arrays.fill(confirmation, '\0');
        }
      }
    };
  }

  @Bean
  @ConditionalOnProperty(name = "app.bootstrap.system-admin-env.enabled", havingValue = "true")
  public ApplicationRunner envSystemAdminBootstrapRunner(
      SystemAdminBootstrapService bootstrapService,
      @Value("${app.bootstrap.system-admin-env.email:}") String email,
      @Value("${app.bootstrap.system-admin-env.display-name:System Administrator}")
          String displayName,
      @Value("${app.bootstrap.system-admin-env.password:}") String password) {
    return (ApplicationArguments args) -> {
      char[] passwordChars = password == null ? null : password.toCharArray();
      try {
        boolean created =
            bootstrapService.bootstrapInitialFromEnvIfEmpty(email, displayName, passwordChars);
        if (created) {
          logger.info("Initial SYSTEM_ADMINISTRATOR account bootstrapped from environment");
        }
      } finally {
        if (passwordChars != null) {
          Arrays.fill(passwordChars, '\0');
        }
      }
    };
  }

  @Bean
  @Profile("production")
  public ApplicationRunner productionBootstrapSafetyRunner(
      SystemAdminBootstrapService bootstrapService) {
    return (ApplicationArguments args) -> bootstrapService.verifyProductionSafety();
  }
}
