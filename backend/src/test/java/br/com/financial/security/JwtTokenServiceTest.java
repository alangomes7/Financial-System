package br.com.financial.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.UnauthorizedException;
import br.com.financial.config.AuthProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

  private static final String VALID_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  private static final class MutableClock extends Clock {
    private Instant now;

    private MutableClock(Instant now) {
      this.now = now;
    }

    void advanceSeconds(long seconds) {
      this.now = this.now.plusSeconds(seconds);
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  private AuthProperties defaultProperties() {
    AuthProperties props = new AuthProperties();
    props.setJwtSecret(VALID_SECRET);
    props.setIssuer("financial-system-test");
    props.setAccessTokenExpirationSeconds(60);
    props.setRefreshTokenExpirationSeconds(300);
    return props;
  }

  @Test
  void shouldRoundTripAccessAndRefreshTokensForCompanyAndAdmin() {
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    JwtTokenService service = new JwtTokenService(defaultProperties(), clock);

    AuthenticatedPrincipal companyPrincipal =
        new AuthenticatedPrincipal(
            UUID.randomUUID(), AccountType.COMPANY_ACCOUNT, UUID.randomUUID(), "user@company.com");
    String companyAccess = service.generateAccessToken(companyPrincipal);
    String companyRefresh = service.generateRefreshToken(companyPrincipal);

    assertThat(service.parseAndValidate(companyAccess, TokenType.ACCESS)).isEqualTo(companyPrincipal);
    assertThat(service.parseAndValidate(companyRefresh, TokenType.REFRESH))
        .isEqualTo(companyPrincipal);

    AuthenticatedPrincipal adminPrincipal =
        new AuthenticatedPrincipal(UUID.randomUUID(), AccountType.SYSTEM_ADMIN, null, "admin@sys.com");
    String adminAccess = service.generateAccessToken(adminPrincipal);
    String adminRefresh = service.generateRefreshToken(adminPrincipal);

    assertThat(service.parseAndValidate(adminAccess, TokenType.ACCESS)).isEqualTo(adminPrincipal);
    assertThat(service.parseAndValidate(adminRefresh, TokenType.REFRESH)).isEqualTo(adminPrincipal);
  }

  @Test
  void shouldRejectMismatchedTokenTypes() {
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    JwtTokenService service = new JwtTokenService(defaultProperties(), clock);
    AuthenticatedPrincipal principal =
        new AuthenticatedPrincipal(UUID.randomUUID(), AccountType.SYSTEM_ADMIN, null, "admin@sys.com");

    String access = service.generateAccessToken(principal);
    String refresh = service.generateRefreshToken(principal);

    assertThatThrownBy(() -> service.parseAndValidate(access, TokenType.REFRESH))
        .isInstanceOf(UnauthorizedException.class);
    assertThatThrownBy(() -> service.parseAndValidate(refresh, TokenType.ACCESS))
        .isInstanceOf(UnauthorizedException.class);
  }

  @Test
  void shouldRejectExpiredToken() {
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    JwtTokenService service = new JwtTokenService(defaultProperties(), clock);
    AuthenticatedPrincipal principal =
        new AuthenticatedPrincipal(UUID.randomUUID(), AccountType.SYSTEM_ADMIN, null, "admin@sys.com");

    String access = service.generateAccessToken(principal);
    clock.advanceSeconds(61);

    assertThatThrownBy(() -> service.parseAndValidate(access, TokenType.ACCESS))
        .isInstanceOf(UnauthorizedException.class);
  }

  @Test
  void shouldRejectTamperedOrMalformedTokensAndShortSecrets() {
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    JwtTokenService service = new JwtTokenService(defaultProperties(), clock);
    AuthenticatedPrincipal principal =
        new AuthenticatedPrincipal(UUID.randomUUID(), AccountType.SYSTEM_ADMIN, null, "admin@sys.com");

    String access = service.generateAccessToken(principal);
    String tampered = access.substring(0, access.length() - 2) + "xx";

    assertThatThrownBy(() -> service.parseAndValidate(tampered, TokenType.ACCESS))
        .isInstanceOf(UnauthorizedException.class);
    assertThatThrownBy(() -> service.parseAndValidate("not-a-jwt", TokenType.ACCESS))
        .isInstanceOf(UnauthorizedException.class);

    AuthProperties shortSecretProps = defaultProperties();
    shortSecretProps.setJwtSecret(Base64.getEncoder().encodeToString("too-short".getBytes()));
    assertThatThrownBy(() -> new JwtTokenService(shortSecretProps, clock))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void shouldRevokeAccessAndRefreshTokensUntilExpiration() {
    MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    RevokedTokenService revokedTokenService = new RevokedTokenService(clock);
    JwtTokenService service = new JwtTokenService(defaultProperties(), clock, revokedTokenService);

    AuthenticatedPrincipal principal =
        new AuthenticatedPrincipal(
            UUID.randomUUID(), AccountType.COMPANY_ACCOUNT, UUID.randomUUID(), "user@company.com");
    String access = service.generateAccessToken(principal);
    String refresh = service.generateRefreshToken(principal);

    assertThat(service.parseAndValidate(access, TokenType.ACCESS)).isEqualTo(principal);
    assertThat(service.parseAndValidate(refresh, TokenType.REFRESH)).isEqualTo(principal);

    service.revokeIfValid(access);
    service.revokeIfValid(refresh);

    assertThatThrownBy(() -> service.parseAndValidate(access, TokenType.ACCESS))
        .isInstanceOf(UnauthorizedException.class)
        .hasMessageContaining("revoked");
    assertThatThrownBy(() -> service.parseAndValidate(refresh, TokenType.REFRESH))
        .isInstanceOf(UnauthorizedException.class)
        .hasMessageContaining("revoked");
  }
}
