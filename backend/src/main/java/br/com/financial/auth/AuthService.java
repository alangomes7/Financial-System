package br.com.financial.auth;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.company.CompanyRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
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

  private final AuthAccountRepository authAccountRepository;
  private final CompanyRepository companyRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final PasswordEncoder passwordEncoder;
  private final AuditService auditService;
  private final JwtEncoder jwtEncoder;
  private final String issuer;
  private final Duration accessTokenTtl;
  private final Duration refreshTokenTtl;
  private final String dummyPasswordHash;

  public AuthService(
      AuthAccountRepository authAccountRepository,
      CompanyRepository companyRepository,
      RefreshTokenRepository refreshTokenRepository,
      PasswordEncoder passwordEncoder,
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
    this.authAccountRepository = authAccountRepository;
    this.companyRepository = companyRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.passwordEncoder = passwordEncoder;
    this.auditService = auditService;
    this.jwtEncoder = jwtEncoder;
    this.issuer = issuer;
    this.accessTokenTtl = accessTokenTtl;
    this.refreshTokenTtl = refreshTokenTtl;
    this.dummyPasswordHash = passwordEncoder.encode("timing-equalization-placeholder-secret");
  }

  @Transactional
  public TokenResponse loginCompany(LoginRequest request) {
    return authenticate(request, AccountType.COMPANY);
  }

  @Transactional
  public TokenResponse loginSystemAdmin(LoginRequest request) {
    return authenticate(request, AccountType.SYSTEM_ADMINISTRATOR);
  }

  private TokenResponse authenticate(LoginRequest request, AccountType expectedType) {
    Optional<AuthAccountModel> maybeAccount =
        authAccountRepository.findByEmailIgnoreCase(request.email().trim());
    String targetHash =
        maybeAccount.map(AuthAccountModel::getPasswordHash).orElse(dummyPasswordHash);
    boolean passwordMatches = passwordEncoder.matches(request.password(), targetHash);

    if (maybeAccount.isEmpty() || !passwordMatches) {
      auditService.recordFailedLogin();
      throw new InvalidCredentialsException();
    }

    AuthAccountModel account = maybeAccount.get();
    if (account.getAccountType() != expectedType || !isAccountAndCompanyActive(account)) {
      auditService.recordFailedLogin();
      throw new InvalidCredentialsException();
    }

    TokenResponse response = issueTokens(account, null);
    auditService.record(
        account.getCompanyId(),
        account.getId(),
        account.getAccountType(),
        AuditAction.AUTH_LOGIN_SUCCEEDED,
        "AUTH_ACCOUNT",
        account.getId());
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
    AuthAccountModel account = current.getAccount();
    if (!isAccountAndCompanyActive(account)) {
      current.setRevokedAt(now);
      throw new InvalidCredentialsException();
    }

    return issueTokens(account, current);
  }

  @Transactional
  public void logout(String rawRefreshToken) {
    refreshTokenRepository
        .findByTokenHashForUpdate(hashToken(rawRefreshToken))
        .ifPresent(
            token -> {
              if (token.getRevokedAt() == null) {
                token.setRevokedAt(LocalDateTime.now(ZoneOffset.UTC));
                AuthAccountModel account = token.getAccount();
                auditService.record(
                    account.getCompanyId(),
                    account.getId(),
                    account.getAccountType(),
                    AuditAction.AUTH_LOGOUT_SUCCEEDED,
                    "AUTH_SESSION",
                    token.getId());
              }
            });
  }

  private boolean isAccountAndCompanyActive(AuthAccountModel account) {
    if (!account.isActive()) {
      return false;
    }
    if (account.getAccountType() == AccountType.COMPANY) {
      return account.getCompanyId() != null
          && companyRepository.existsByIdAndActiveTrue(account.getCompanyId());
    }
    return account.getCompanyId() == null;
  }

  private TokenResponse issueTokens(AuthAccountModel account, RefreshToken existingRefreshToken) {
    String refreshToken = generateRefreshToken();
    String tokenHash = hashToken(refreshToken);
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    RefreshToken refreshSession;
    if (existingRefreshToken == null) {
      refreshSession =
          refreshTokenRepository.saveAndFlush(
              new RefreshToken(account, tokenHash, now.plus(refreshTokenTtl), now));
    } else {
      existingRefreshToken.setTokenHash(tokenHash);
      existingRefreshToken.setExpiresAt(now.plus(refreshTokenTtl));
      refreshSession = existingRefreshToken;
    }

    Instant issuedAt = Instant.now();
    JwtClaimsSet.Builder claimsBuilder =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .issuedAt(issuedAt)
            .expiresAt(issuedAt.plus(accessTokenTtl))
            .subject(account.getId().toString())
            .claim("account_type", account.getAccountType().name())
            .claim("sid", refreshSession.getId().toString());
    if (account.getAccountType() == AccountType.COMPANY && account.getCompanyId() != null) {
      claimsBuilder.claim("company_id", account.getCompanyId().toString());
    }

    String accessToken =
        jwtEncoder
            .encode(
                JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(), claimsBuilder.build()))
            .getTokenValue();

    return new TokenResponse(
        "Bearer",
        accessToken,
        accessTokenTtl.toSeconds(),
        refreshToken,
        new AuthenticatedAccountResponse(
            account.getId(),
            account.getAccountType(),
            account.getCompanyId(),
            account.getDisplayName(),
            account.getEmail()));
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
