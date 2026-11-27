package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.financial.shared.config.AuthTokenConfiguration;
import br.com.financial.shared.config.SecurityConfig;
import br.com.financial.user.Role;
import br.com.financial.user.UserModel;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

class AuthTokenConfigurationTest {

  private static final String ENCODED_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

  @Test
  void validatesTokenSignatureIssuerAndActiveSession() {
    AuthTokenConfiguration configuration = new AuthTokenConfiguration();
    var secretKey = configuration.jwtSecretKey(ENCODED_SECRET);
    var encoder = configuration.jwtEncoder(secretKey);
    RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
    UserModel user =
        new UserModel(
            UUID.randomUUID(),
            "Test User",
            "test@example.com",
            "encoded",
            Set.of(new Role(UUID.randomUUID(), "CUSTOMER")),
            true,
            LocalDateTime.now(),
            LocalDateTime.now());
    RefreshToken session =
        new RefreshToken(
            user,
            "hashed-token",
            LocalDateTime.now(ZoneOffset.UTC).plusDays(1),
            LocalDateTime.now());
    when(repository.findById(session.getId())).thenReturn(Optional.of(session));
    var decoder = configuration.jwtDecoder(secretKey, "financial-system", repository);

    Instant now = Instant.now();
    String accessToken =
        encoder
            .encode(
                JwtEncoderParameters.from(
                    JwsHeader.with(MacAlgorithm.HS256).build(),
                    JwtClaimsSet.builder()
                        .issuer("financial-system")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(60))
                        .subject(user.getId().toString())
                        .claim("sid", session.getId().toString())
                        .build()))
            .getTokenValue();

    assertThat(decoder.decode(accessToken).getSubject()).isEqualTo(user.getId().toString());

    session.setRevokedAt(LocalDateTime.now(ZoneOffset.UTC));
    assertThatThrownBy(() -> decoder.decode(accessToken)).isInstanceOf(JwtException.class);
  }

  @Test
  void rejectsJwtSecretsShorterThan256Bits() {
    AuthTokenConfiguration configuration = new AuthTokenConfiguration();

    assertThatThrownBy(() -> configuration.jwtSecretKey("c2hvcnQ="))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("at least 32 bytes");
  }

  @Test
  void mapsAllRoleClaimsToSpringAuthorities() {
    var jwt =
        org.springframework.security.oauth2.jwt.Jwt.withTokenValue("token")
            .header("alg", "HS256")
            .claim("roles", List.of("ADMINISTRATOR", "CUSTOMER"))
            .build();

    var authentication = new SecurityConfig().jwtAuthenticationConverter().convert(jwt);

    assertThat(authentication.getAuthorities())
        .extracting(authority -> authority.getAuthority())
        .containsExactlyInAnyOrder("ROLE_ADMINISTRATOR", "ROLE_CUSTOMER", "FACTOR_BEARER");
  }

  @Test
  void authRecordsRedactCredentialsAndTokensInToString() {
    var user =
        new AuthenticatedUserResponse(
            UUID.randomUUID(), "Test User", "user@example.com", List.of("CUSTOMER"));
    var loginRequest = new LoginRequest("user@example.com", "secret-password-value");
    var refreshRequest = new RefreshRequest("secret-refresh-token");
    var logoutRequest = new LogoutRequest("secret-logout-token");
    var tokenResponse =
        new TokenResponse("Bearer", "secret-access-jwt", 900L, "secret-refresh-token", user);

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
}
