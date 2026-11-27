package br.com.financial.user;

import java.io.Console;
import java.util.Arrays;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.admin.reset-superuser-password", havingValue = "true")
public class SuperuserPasswordResetRunner implements ApplicationRunner {

  private final SuperuserPasswordResetService passwordResetService;

  public SuperuserPasswordResetRunner(SuperuserPasswordResetService passwordResetService) {
    this.passwordResetService = passwordResetService;
  }

  @Override
  public void run(ApplicationArguments args) {
    Console console = System.console();
    if (console == null) {
      throw new IllegalStateException(
          "Password reset requires an interactive terminal; do not pass the password as an argument");
    }

    char[] password = console.readPassword("New superuser password (12-256 characters): ");
    char[] confirmation = console.readPassword("Confirm new superuser password: ");
    try {
      if (password == null || confirmation == null) {
        throw new IllegalStateException("Password input was cancelled; no password was changed");
      }
      if (!Arrays.equals(password, confirmation)) {
        throw new IllegalArgumentException("Passwords do not match; no password was changed");
      }

      passwordResetService.resetPassword(password);
      console.printf("Password reset successfully for %s.%n", "dev@financial.com");
    } finally {
      if (password != null) {
        Arrays.fill(password, '\0');
      }
      if (confirmation != null) {
        Arrays.fill(confirmation, '\0');
      }
    }
  }
}
