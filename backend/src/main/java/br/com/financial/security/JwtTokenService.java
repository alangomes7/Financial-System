package br.com.financial.security;

import br.com.financial.common.exception.UnauthorizedException;
import br.com.financial.config.AuthProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class JwtTokenService {

  private static final String CLAIM_TOKEN_TYPE = "token_type";
  private static final String CLAIM_ACCOUNT_TYPE = "account_type";
  private static final String CLAIM_EMAIL = "email";
  private static final String CLAIM_COMPANY_ID = "company_id";

  private final AuthProperties authProperties;
  private final Clock clock;
  private final RevokedTokenService revokedTokenService;
  private final JwtEncoder jwtEncoder;
  private final NimbusJwtDecoder jwtDecoder;

  public JwtTokenService(AuthProperties authProperties, Clock clock) {
    this(authProperties, clock, new RevokedTokenService(clock));
  }

  @org.springframework.beans.factory.annotation.Autowired
  public JwtTokenService(
      AuthProperties authProperties, Clock clock, RevokedTokenService revokedTokenService) {
    this.authProperties = authProperties;
    this.clock = clock;
    this.revokedTokenService = revokedTokenService;

    if (!StringUtils.hasText(authProperties.getJwtSecret())) {
      throw new IllegalStateException("app.auth.jwt-secret must be configured");
    }

    byte[] keyBytes;
    try {
      keyBytes = Base64.getDecoder().decode(authProperties.getJwtSecret());
    } catch (IllegalArgumentException ex) {
      throw new IllegalStateException("app.auth.jwt-secret must be valid Base64", ex);
    }

    if (keyBytes.length < 32) {
      throw new IllegalStateException(
          "app.auth.jwt-secret must decode to at least 32 bytes for HS256");
    }

    SecretKey secretKey = new SecretKeySpec(keyBytes, "HmacSHA256");
    this.jwtEncoder =
        NimbusJwtEncoder.withSecretKey(secretKey).algorithm(MacAlgorithm.HS256).build();

    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
    JwtTimestampValidator timestampValidator = new JwtTimestampValidator(Duration.ZERO);
    timestampValidator.setClock(clock);
    OAuth2TokenValidator<Jwt> validator =
        new DelegatingOAuth2TokenValidator<>(
            timestampValidator, new JwtIssuerValidator(authProperties.getIssuer()));
    decoder.setJwtValidator(validator);
    this.jwtDecoder = decoder;
  }

  public String generateAccessToken(AuthenticatedPrincipal principal) {
    return generateToken(
        principal, TokenType.ACCESS, authProperties.getAccessTokenExpirationSeconds());
  }

  public String generateRefreshToken(AuthenticatedPrincipal principal) {
    return generateToken(
        principal, TokenType.REFRESH, authProperties.getRefreshTokenExpirationSeconds());
  }

  public long getAccessTokenExpirationSeconds() {
    return authProperties.getAccessTokenExpirationSeconds();
  }

  public AuthenticatedPrincipal parseAndValidate(String token, TokenType expectedType) {
    if (!StringUtils.hasText(token)) {
      throw new UnauthorizedException("Invalid or expired token");
    }

    Jwt jwt;
    try {
      jwt = jwtDecoder.decode(token);
    } catch (JwtException | IllegalArgumentException ex) {
      throw new UnauthorizedException("Invalid or expired token");
    }

    if (revokedTokenService != null && revokedTokenService.isRevoked(jwt.getId())) {
      throw new UnauthorizedException("Session has been revoked");
    }

    String tokenTypeClaim = jwt.getClaimAsString(CLAIM_TOKEN_TYPE);
    if (!expectedType.name().equals(tokenTypeClaim)) {
      throw new UnauthorizedException("Invalid token type");
    }

    UUID accountId = parseUuid(jwt.getSubject(), "subject");
    AccountType accountType = parseAccountType(jwt.getClaimAsString(CLAIM_ACCOUNT_TYPE));
    String email = jwt.getClaimAsString(CLAIM_EMAIL);
    if (!StringUtils.hasText(email)) {
      throw new UnauthorizedException("Invalid token claims");
    }

    String companyIdClaim = jwt.getClaimAsString(CLAIM_COMPANY_ID);
    UUID companyId = null;
    if (accountType == AccountType.COMPANY_ACCOUNT) {
      companyId = parseUuid(companyIdClaim, CLAIM_COMPANY_ID);
    } else if (StringUtils.hasText(companyIdClaim)) {
      throw new UnauthorizedException("Invalid token claims");
    }

    return new AuthenticatedPrincipal(accountId, accountType, companyId, email);
  }

  public void revokeIfValid(String token) {
    if (!StringUtils.hasText(token) || revokedTokenService == null) {
      return;
    }
    try {
      Jwt jwt = jwtDecoder.decode(token.trim());
      revokedTokenService.revokeToken(jwt.getId(), jwt.getExpiresAt());
    } catch (JwtException | IllegalArgumentException ignored) {
      // already invalid or expired; no revocation entry needed
    }
  }

  private String generateToken(
      AuthenticatedPrincipal principal, TokenType tokenType, long ttlSeconds) {
    Instant now = clock.instant();
    Instant expiresAt = now.plusSeconds(ttlSeconds);

    JwtClaimsSet.Builder claims =
        JwtClaimsSet.builder()
            .issuer(authProperties.getIssuer())
            .subject(principal.accountId().toString())
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(UUID.randomUUID().toString())
            .claim(CLAIM_TOKEN_TYPE, tokenType.name())
            .claim(CLAIM_ACCOUNT_TYPE, principal.accountType().name())
            .claim(CLAIM_EMAIL, principal.email());

    if (principal.accountType() == AccountType.COMPANY_ACCOUNT) {
      if (principal.companyId() == null) {
        throw new IllegalArgumentException("Company account principal requires companyId");
      }
      claims.claim(CLAIM_COMPANY_ID, principal.companyId().toString());
    }

    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
  }

  private static UUID parseUuid(String raw, String claimName) {
    if (!StringUtils.hasText(raw)) {
      throw new UnauthorizedException("Missing token claim: " + claimName);
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException ex) {
      throw new UnauthorizedException("Invalid token claim: " + claimName);
    }
  }

  private static AccountType parseAccountType(String raw) {
    if (!StringUtils.hasText(raw)) {
      throw new UnauthorizedException("Missing token account type");
    }
    try {
      return AccountType.valueOf(raw);
    } catch (IllegalArgumentException ex) {
      throw new UnauthorizedException("Invalid token account type");
    }
  }
}
