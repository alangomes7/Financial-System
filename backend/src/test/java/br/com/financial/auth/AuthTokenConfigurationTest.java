package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.financial.company.CompanyRepository;
import br.com.financial.shared.config.AuthTokenConfiguration;
import br.com.financial.shared.config.SecurityConfig;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

class AuthTokenConfigurationTest {

  private static final String ENCODED_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  @Test
  void validatesCompanyAndAdminSessionsIncludingCompanyActiveAndClaimMatch() {
    AuthTokenConfiguration configuration = new AuthTokenConfiguration();
    var secretKey = configuration.jwtSecretKey(ENCODED_SECRET);
    JwtEncoder encoder = configuration.jwtEncoder(secretKey);
    RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    CompanyRepository companyRepository = mock(CompanyRepository.class);

    UUID companyId = UUID.randomUUID();
    AuthAccountModel companyAccount =
        new AuthAccountModel(
            AccountType.COMPANY,
            companyId,
            "Empresa Teste",
            "empresa@example.com",
            "encoded",
            true);
    UUID companyAccountId = UUID.randomUUID();
    ReflectionTestUtils.setField(companyAccount, "id", companyAccountId);

    RefreshToken companySession =
        new RefreshToken(
            companyAccount,
            "hashed-token-company",
            LocalDateTime.now(ZoneOffset.UTC).plusDays(1),
            LocalDateTime.now());
    when(refreshTokenRepository.findWithAccountById(companySession.getId()))
        .thenReturn(Optional.of(companySession));
    when(companyRepository.existsByIdAndActiveTrue(companyId)).thenReturn(true);

    AuthAccountModel adminAccount =
        new AuthAccountModel(
            AccountType.SYSTEM_ADMINISTRATOR,
            null,
            "Platform Admin",
            "admin@example.com",
            "encoded",
            true);
    UUID adminAccountId = UUID.randomUUID();
    ReflectionTestUtils.setField(adminAccount, "id", adminAccountId);

    RefreshToken adminSession =
        new RefreshToken(
            adminAccount,
            "hashed-token-admin",
            LocalDateTime.now(ZoneOffset.UTC).plusDays(1),
            LocalDateTime.now());
    when(refreshTokenRepository.findWithAccountById(adminSession.getId()))
        .thenReturn(Optional.of(adminSession));

    var decoder =
        configuration.jwtDecoder(
            secretKey, "financial-system", refreshTokenRepository, companyRepository);

    String companyToken =
        encodeToken(
            encoder,
            companyAccountId,
            companySession.getId(),
            AccountType.COMPANY,
            companyId.toString());
    assertThat(decoder.decode(companyToken).getSubject()).isEqualTo(companyAccountId.toString());

    String adminToken =
        encodeToken(
            encoder, adminAccountId, adminSession.getId(), AccountType.SYSTEM_ADMINISTRATOR, null);
    assertThat(decoder.decode(adminToken).getSubject()).isEqualTo(adminAccountId.toString());

    // Mismatched company_id claim fails
    String wrongCompanyToken =
        encodeToken(
            encoder,
            companyAccountId,
            companySession.getId(),
            AccountType.COMPANY,
            UUID.randomUUID().toString());
    assertThatThrownBy(() -> decoder.decode(wrongCompanyToken)).isInstanceOf(JwtException.class);

    // Mismatched account_type fails
    String wrongTypeToken =
        encodeToken(
            encoder,
            companyAccountId,
            companySession.getId(),
            AccountType.SYSTEM_ADMINISTRATOR,
            null);
    assertThatThrownBy(() -> decoder.decode(wrongTypeToken)).isInstanceOf(JwtException.class);

    // Inactive company invalidates company token immediately
    when(companyRepository.existsByIdAndActiveTrue(companyId)).thenReturn(false);
    assertThatThrownBy(() -> decoder.decode(companyToken)).isInstanceOf(JwtException.class);

    // Restoring company and revoking session invalidates token
    when(companyRepository.existsByIdAndActiveTrue(companyId)).thenReturn(true);
    companySession.setRevokedAt(LocalDateTime.now(ZoneOffset.UTC));
    assertThatThrownBy(() -> decoder.decode(companyToken)).isInstanceOf(JwtException.class);

    // Inactive admin account invalidates admin token
    adminAccount.setActive(false);
    assertThatThrownBy(() -> decoder.decode(adminToken)).isInstanceOf(JwtException.class);
  }

  @Test
  void rejectsJwtSecretsShorterThan256Bits() {
    AuthTokenConfiguration configuration = new AuthTokenConfiguration();

    assertThatThrownBy(() -> configuration.jwtSecretKey("c2hvcnQ="))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("at least 32 bytes");
  }

  @Test
  void mapsAccountTypeClaimToSpringAuthority() {
    var companyJwt =
        org.springframework.security.oauth2.jwt.Jwt.withTokenValue("token")
            .header("alg", "HS256")
            .claim("account_type", "COMPANY")
            .build();
    var adminJwt =
        org.springframework.security.oauth2.jwt.Jwt.withTokenValue("token")
            .header("alg", "HS256")
            .claim("account_type", "SYSTEM_ADMINISTRATOR")
            .build();

    var converter = new SecurityConfig().jwtAuthenticationConverter();
    var companyAuth = converter.convert(companyJwt);
    var adminAuth = converter.convert(adminJwt);

    assertThat(companyAuth.getAuthorities())
        .extracting(authority -> authority.getAuthority())
        .containsExactlyInAnyOrder("ROLE_COMPANY", "FACTOR_BEARER");
    assertThat(adminAuth.getAuthorities())
        .extracting(authority -> authority.getAuthority())
        .containsExactlyInAnyOrder("ROLE_SYSTEM_ADMINISTRATOR", "FACTOR_BEARER");
  }

  @Test
  void authRecordsRedactCredentialsAndTokensInToString() {
    var account =
        new AuthenticatedAccountResponse(
            UUID.randomUUID(),
            AccountType.COMPANY,
            UUID.randomUUID(),
            "Empresa Teste",
            "empresa@example.com");
    var loginRequest = new LoginRequest("empresa@example.com", "secret-password-value");
    var refreshRequest = new RefreshRequest("secret-refresh-token");
    var logoutRequest = new LogoutRequest("secret-logout-token");
    var tokenResponse =
        new TokenResponse("Bearer", "secret-access-jwt", 900L, "secret-refresh-token", account);

    assertThat(loginRequest.toString())
        .doesNotContain("secret-password-value")
        .contains("[REDACTED]");
    assertThat(refreshRequest.toString())
        .doesNotContain("secret-refresh-token")
        .contains("[REDACTED]");
    assertThat(logoutRequest.toString())
        .doesNotContain("secret-logout-token")
        .contains("[REDACTED]");
    assertThat(tokenResponse.toString())
        .doesNotContain("secret-access-jwt")
        .doesNotContain("secret-refresh-token")
        .contains("[REDACTED]");
  }

  private String encodeToken(
      JwtEncoder encoder,
      UUID accountId,
      UUID sessionId,
      AccountType accountType,
      String companyId) {
    Instant now = Instant.now();
    JwtClaimsSet.Builder claims =
        JwtClaimsSet.builder()
            .issuer("financial-system")
            .issuedAt(now)
            .expiresAt(now.plusSeconds(60))
            .subject(accountId.toString())
            .claim("sid", sessionId.toString())
            .claim("account_type", accountType.name());
    if (companyId != null) {
      claims.claim("company_id", companyId);
    }
    return encoder
        .encode(
            JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
        .getTokenValue();
  }
}
