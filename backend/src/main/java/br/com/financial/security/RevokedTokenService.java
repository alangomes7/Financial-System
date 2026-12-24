package br.com.financial.security;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class RevokedTokenService {

  private static final int CLEANUP_INTERVAL = 256;

  private final java.time.Clock clock;
  private final Map<String, Instant> revokedTokens = new ConcurrentHashMap<>();
  private final AtomicInteger operationCounter = new AtomicInteger(0);

  public void revokeToken(String tokenId, Instant expiresAt) {
    if (!StringUtils.hasText(tokenId)) {
      return;
    }
    Instant now = clock.instant();
    Instant effectiveExpiry = expiresAt != null ? expiresAt : now.plusSeconds(604_800L);
    if (effectiveExpiry.isAfter(now)) {
      revokedTokens.put(tokenId, effectiveExpiry);
    }
    maybePruneExpired(now);
  }

  public boolean isRevoked(String tokenId) {
    if (!StringUtils.hasText(tokenId)) {
      return false;
    }
    Instant now = clock.instant();
    maybePruneExpired(now);
    Instant expiresAt = revokedTokens.get(tokenId);
    if (expiresAt == null) {
      return false;
    }
    if (!expiresAt.isAfter(now)) {
      revokedTokens.remove(tokenId, expiresAt);
      return false;
    }
    return true;
  }

  private void maybePruneExpired(Instant now) {
    if (operationCounter.incrementAndGet() % CLEANUP_INTERVAL == 0) {
      revokedTokens.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
    }
  }
}
