package br.com.financial.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthRateLimitInterceptor implements HandlerInterceptor {

  private final int requestLimit;
  private final long windowNanos = Duration.ofMinutes(1).toNanos();
  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
  private final AtomicLong lastCleanupNanos = new AtomicLong();

  public AuthRateLimitInterceptor(
      @Value("${app.auth.rate-limit.requests-per-minute:10}") int requestLimit) {
    if (requestLimit < 1) {
      throw new IllegalArgumentException("Authentication rate limit must be positive");
    }
    this.requestLimit = requestLimit;
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!"POST".equalsIgnoreCase(request.getMethod())) {
      return true;
    }

    String key = request.getRemoteAddr() + ":" + request.getRequestURI();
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
