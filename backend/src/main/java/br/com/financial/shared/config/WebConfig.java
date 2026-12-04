package br.com.financial.shared.config;

import br.com.financial.auth.AuthRateLimitInterceptor;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Allows the configured frontend origins to call the versioned API from the browser.
 *
 * <p>Origins are explicit (no wildcard) and come from {@code APP_CORS_ALLOWED_ORIGINS}. Spring
 * Security uses this MVC CORS policy for preflight requests.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

  private final List<String> allowedOrigins;
  private final AuthRateLimitInterceptor authRateLimitInterceptor;
  private final boolean requireHttps;

  public WebConfig(
      @Value("${app.cors.allowed-origins}") List<String> allowedOrigins,
      AuthRateLimitInterceptor authRateLimitInterceptor,
      @Value("${app.security.require-https:false}") boolean requireHttps) {
    this.allowedOrigins =
        allowedOrigins.stream()
            .map(s -> s == null ? "" : s.trim())
            .filter(s -> !s.isEmpty())
            .toList();
    this.authRateLimitInterceptor = authRateLimitInterceptor;
    this.requireHttps = requireHttps;
    if (requireHttps
        && this.allowedOrigins.stream().anyMatch(origin -> !origin.startsWith("https://"))) {
      throw new IllegalStateException(
          "Production CORS origins must use HTTPS (APP_CORS_ALLOWED_ORIGINS)");
    }
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(authRateLimitInterceptor).addPathPatterns("/api/v1/auth/**");
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry
        .addMapping("/api/**")
        .allowedOrigins(allowedOrigins.toArray(String[]::new))
        .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        .allowedHeaders("*")
        .maxAge(3600);
  }
}
