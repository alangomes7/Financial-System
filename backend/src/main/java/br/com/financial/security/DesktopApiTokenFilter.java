package br.com.financial.security;

import br.com.financial.common.response.ApiErrorResponse;
import br.com.financial.config.DesktopProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Enforces the per-launch local API secret on desktop mode requests while allowing CORS preflight
 * and local health readiness probes.
 */
@Component
@RequiredArgsConstructor
public class DesktopApiTokenFilter extends OncePerRequestFilter {

  public static final String HEADER_NAME = "X-Desktop-Token";

  private final DesktopProperties desktopProperties;
  private final ObjectMapper objectMapper;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String expectedToken = desktopProperties.getApiToken();
    if (!desktopProperties.isEnabled() || !StringUtils.hasText(expectedToken)) {
      filterChain.doFilter(request, response);
      return;
    }

    if (HttpMethod.OPTIONS.matches(request.getMethod()) || isHealthProbe(request)) {
      filterChain.doFilter(request, response);
      return;
    }

    String providedToken = request.getHeader(HEADER_NAME);
    if (providedToken == null
        || !MessageDigest.isEqual(
            expectedToken.getBytes(StandardCharsets.UTF_8),
            providedToken.getBytes(StandardCharsets.UTF_8))) {
      writeUnauthorizedResponse(request, response);
      return;
    }

    filterChain.doFilter(request, response);
  }

  private static boolean isHealthProbe(HttpServletRequest request) {
    if (!HttpMethod.GET.matches(request.getMethod())) {
      return false;
    }
    String uri = request.getRequestURI();
    return "/actuator/health".equals(uri) || uri.startsWith("/actuator/health/");
  }

  private void writeUnauthorizedResponse(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    response.setStatus(HttpStatus.UNAUTHORIZED.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    ApiErrorResponse body =
        ApiErrorResponse.of(
            HttpStatus.UNAUTHORIZED.value(),
            HttpStatus.UNAUTHORIZED.getReasonPhrase(),
            "Missing or invalid desktop API token",
            request.getRequestURI());
    objectMapper.writeValue(response.getOutputStream(), body);
  }
}
