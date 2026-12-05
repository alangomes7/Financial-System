package br.com.financial.whatsapp.security;

import br.com.financial.auth.RateLimitExceededException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class WhatsAppRateLimitInterceptor implements HandlerInterceptor {

  private final int requestLimit;
  private final long windowNanos = Duration.ofMinutes(1).toNanos();
  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
  private final AtomicLong lastCleanupNanos = new AtomicLong();

  public WhatsAppRateLimitInterceptor(WhatsAppProperties properties) {
    int limit = properties.getRateLimitRequestsPerMinute();
    this.requestLimit = Math.max(1, limit);
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    String method = request.getMethod();
    if (!"POST".equalsIgnoreCase(method) && !"DELETE".equalsIgnoreCase(method)) {
      return true;
    }

    String tenantOrIp = resolveRateLimitSubject(request);
    String bucket = request.getRequestURI().contains("/integration") ? "integration" : "messages";
    String key = tenantOrIp + ":" + bucket;
    long now = System.nanoTime();
    AtomicBoolean allowed = new AtomicBoolean();
    Window current =
        windows.compute(
            key,
            (ignored, window) -> {
              if (window == null || now - window.startedAtNanos() >= windowNanos) {
                allowed.set(true);
                return new Window(now, 1);
              }
              if (window.requestCount() < requestLimit) {
                allowed.set(true);
                return new Window(window.startedAtNanos(), window.requestCount() + 1);
              }
              return window;
            });

    cleanupExpiredWindows(now);
    if (!allowed.get()) {
      long remainingNanos = windowNanos - (now - current.startedAtNanos());
      int retryAfterSeconds = (int) Math.max(1, (remainingNanos + 999_999_999L) / 1_000_000_000L);
      throw new RateLimitExceededException(retryAfterSeconds);
    }
    return true;
  }

  private static String resolveRateLimitSubject(HttpServletRequest request) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
      String companyId = jwt.getClaimAsString("company_id");
      if (companyId != null && !companyId.isBlank()) {
        return "company:" + companyId;
      }
      if (jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
        return "sub:" + jwt.getSubject();
      }
    }
    return "ip:" + request.getRemoteAddr();
  }

  private void cleanupExpiredWindows(long now) {
    long lastCleanup = lastCleanupNanos.get();
    if (now - lastCleanup < windowNanos || !lastCleanupNanos.compareAndSet(lastCleanup, now)) {
      return;
    }
    windows.forEach(
        (key, window) -> {
          if (now - window.startedAtNanos() >= windowNanos) {
            windows.remove(key, window);
          }
        });
  }

  private record Window(long startedAtNanos, int requestCount) {}
}
