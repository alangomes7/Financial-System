package br.com.financial.auth;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.user.UserModel;
import br.com.financial.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final AuthenticationManager authenticationManager;
  private final UserRepository userRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final AuditService auditService;
  private final JwtEncoder jwtEncoder;
  private final String issuer;
  private final Duration accessTokenTtl;
  private final Duration refreshTokenTtl;

  public AuthService(
      AuthenticationManager authenticationManager,
      UserRepository userRepository,
      RefreshTokenRepository refreshTokenRepository,
      AuditService auditService,
      JwtEncoder jwtEncoder,
      @Value("${app.auth.jwt-issuer}") String issuer,
      @Value("${app.auth.access-token-ttl}") Duration accessTokenTtl,
      @Value("${app.auth.refresh-token-ttl}") Duration refreshTokenTtl) {
    if (accessTokenTtl.isNegative() || accessTokenTtl.isZero()) {
      throw new IllegalArgumentException("Access token TTL must be positive");
    }
    if (refreshTokenTtl.isNegative() || refreshTokenTtl.isZero()) {
      throw new IllegalArgumentException("Refresh token TTL must be positive");
    }
    this.authenticationManager = authenticationManager;
    this.userRepository = userRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.auditService = auditService;
    this.jwtEncoder = jwtEncoder;
    this.issuer = issuer;
    this.accessTokenTtl = accessTokenTtl;
    this.refreshTokenTtl = refreshTokenTtl;
  }

  @Transactional
  public TokenResponse login(LoginRequest request) {
    try {
      authenticationManager.authenticate(
          UsernamePasswordAuthenticationToken.unauthenticated(
              request.email().trim(), request.password()));
    } catch (BadCredentialsException | DisabledException ex) {
      auditService.recordFailedLogin();
      throw new InvalidCredentialsException();
    }

    UserModel user =
        userRepository
            .findByEmailIgnoreCase(request.email().trim())
            .orElseThrow(() -> new IllegalStateException("Authenticated user was not found"));
    TokenResponse response = issueTokens(user, null);
    auditService.record(user.getId(), AuditAction.AUTH_LOGIN_SUCCEEDED, "USER", user.getId());
    return response;
  }

  @Transactional(noRollbackFor = InvalidCredentialsException.class)
  public TokenResponse refresh(String rawRefreshToken) {
    RefreshToken current =
        refreshTokenRepository
            .findByTokenHashForUpdate(hashToken(rawRefreshToken))
            .orElseThrow(InvalidCredentialsException::new);
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

    if (current.getRevokedAt() != null || !current.getExpiresAt().isAfter(now)) {
      throw new InvalidCredentialsException();
    }
    if (!current.getUser().isActive()) {
      current.setRevokedAt(now);
      throw new InvalidCredentialsException();
    }

    return issueTokens(current.getUser(), current);
  }

  @Transactional
  public void logout(String rawRefreshToken) {
    refreshTokenRepository
        .findByTokenHashForUpdate(hashToken(rawRefreshToken))
        .ifPresent(
            token -> {
              if (token.getRevokedAt() == null) {
                token.setRevokedAt(LocalDateTime.now(ZoneOffset.UTC));
                auditService.record(
                    token.getUser().getId(),
                    AuditAction.AUTH_LOGOUT_SUCCEEDED,
                    "AUTH_SESSION",
                    token.getId());
              }
            });
  }

  private TokenResponse issueTokens(UserModel user, RefreshToken existingRefreshToken) {
    String refreshToken = generateRefreshToken();
    String tokenHash = hashToken(refreshToken);
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    RefreshToken refreshSession;
    if (existingRefreshToken == null) {
      refreshSession =
          refreshTokenRepository.saveAndFlush(
              new RefreshToken(user, tokenHash, now.plus(refreshTokenTtl), now));
    } else {
      existingRefreshToken.setTokenHash(tokenHash);
      existingRefreshToken.setExpiresAt(now.plus(refreshTokenTtl));
      refreshSession = existingRefreshToken;
    }

    Instant issuedAt = Instant.now();
    String accessToken =
        jwtEncoder
            .encode(
                JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(),
                    JwtClaimsSet.builder()
                        .issuer(issuer)
                        .issuedAt(issuedAt)
                        .expiresAt(issuedAt.plus(accessTokenTtl))
                        .subject(user.getId().toString())
                        .claim(
                            "roles",
                            user.getRoles().stream().map(role -> role.getName()).sorted().toList())
                        .claim("sid", refreshSession.getId().toString())
                        .build()))
            .getTokenValue();

    return new TokenResponse(
        "Bearer",
        accessToken,
        accessTokenTtl.toSeconds(),
        refreshToken,
        new AuthenticatedUserResponse(
            user.getId(),
            user.getFullName(),
            user.getEmail(),
            user.getRoles().stream().map(role -> role.getName()).sorted().toList()));
  }

  private String generateRefreshToken() {
    byte[] bytes = new byte[32];
    SECURE_RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private String hashToken(String token) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is required by the Java runtime", ex);
    }
  }
}
