package br.com.financial.config;

import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Ensures the parent directory for a file-backed SQLite datasource exists before HikariCP/Flyway
 * opens the database file. Runs as a {@link BeanFactoryPostProcessor} so properties from profiles
 * and {@code @DynamicPropertySource} are already resolved.
 */
@Component
public class SqliteDirectoryInitializer implements BeanFactoryPostProcessor, EnvironmentAware {

  private static final String SQLITE_PREFIX = "jdbc:sqlite:";
  private Environment environment;

  @Override
  public void setEnvironment(Environment environment) {
    this.environment = environment;
  }

  @Override
  public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory)
      throws BeansException {
    if (environment == null) {
      return;
    }
    ensureParentDirectoryExists(environment.getProperty("spring.datasource.url"));
  }

  static void ensureParentDirectoryExists(String url) {
    if (!StringUtils.hasText(url) || !url.startsWith(SQLITE_PREFIX)) {
      return;
    }

    String rawPath = url.substring(SQLITE_PREFIX.length());
    int queryIndex = rawPath.indexOf('?');
    if (queryIndex >= 0) {
      rawPath = rawPath.substring(0, queryIndex);
    }

    String trimmed = rawPath.trim();
    if (!StringUtils.hasText(trimmed)
        || ":memory:".equalsIgnoreCase(trimmed)
        || trimmed.startsWith("file::memory:")
        || trimmed.contains("mode=memory")) {
      return;
    }

    if (trimmed.startsWith("file:")) {
      trimmed = trimmed.substring("file:".length());
    }

    Path dbPath = Path.of(trimmed).toAbsolutePath().normalize();
    Path parent = dbPath.getParent();
    if (parent != null) {
      try {
        Files.createDirectories(parent);
      } catch (Exception ex) {
        throw new IllegalStateException(
            "Failed to create SQLite database directory: " + parent, ex);
      }
    }
  }
}
