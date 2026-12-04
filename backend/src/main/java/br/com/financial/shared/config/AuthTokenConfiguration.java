package br.com.financial.shared.config;

import br.com.financial.auth.AccountType;
import br.com.financial.auth.AuthAccountModel;
import br.com.financial.auth.RefreshTokenRepository;
import br.com.financial.company.CompanyRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
public class AuthTokenConfiguration {

  @Bean
  public SecretKey jwtSecretKey(@Value("${app.auth.jwt-secret}") String encodedSecret) {
    byte[] secret;
    try {
      secret = Base64.getDecoder().decode(encodedSecret);
    } catch (IllegalArgumentException ex) {
      throw new IllegalStateException("APP_AUTH_JWT_SECRET must be valid Base64", ex);
    }

    if (secret.length < 32) {
      throw new IllegalStateException(
          "APP_AUTH_JWT_SECRET must decode to at least 32 bytes for HS256");
    }

    return new SecretKeySpec(secret, "HmacSHA256");
  }

  @Bean
  public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
  }

  @Bean
  public JwtDecoder jwtDecoder(
      SecretKey jwtSecretKey,
      @Value("${app.auth.jwt-issuer}") String issuer,
      RefreshTokenRepository refreshTokenRepository,
      CompanyRepository companyRepository) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
    OAuth2TokenValidator<Jwt> activeSessionValidator =
        jwt -> {
          UUID sessionId;
          AccountType claimedType;
          try {
            sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
            String rawType = jwt.getClaimAsString("account_type");
            if (rawType == null || rawType.isBlank()) {
              return invalidToken("Missing account_type claim");
            }
            claimedType = AccountType.valueOf(rawType);
          } catch (IllegalArgumentException | NullPointerException ex) {
            return invalidToken("Invalid token session");
          }

          return refreshTokenRepository
              .findWithAccountById(sessionId)
              .filter(
                  token ->
                      token.getRevokedAt() == null
                          && token.getExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC)))
              .filter(
                  token ->
                      matchesActiveAccount(jwt, claimedType, token.getAccount(), companyRepository))
              .map(token -> OAuth2TokenValidatorResult.success())
              .orElseGet(() -> invalidToken("Token session is inactive"));
        };
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer), activeSessionValidator));
    return decoder;
  }

  private boolean matchesActiveAccount(
      Jwt jwt,
      AccountType claimedType,
      AuthAccountModel account,
      CompanyRepository companyRepository) {
    if (account == null || !account.isActive() || account.getAccountType() != claimedType) {
      return false;
    }
    if (!account.getId().toString().equals(jwt.getSubject())) {
      return false;
    }
    if (claimedType == AccountType.COMPANY) {
      String rawCompanyId = jwt.getClaimAsString("company_id");
      if (rawCompanyId == null || rawCompanyId.isBlank() || account.getCompanyId() == null) {
        return false;
      }
      if (!account.getCompanyId().toString().equals(rawCompanyId)) {
        return false;
      }
      return companyRepository.existsByIdAndActiveTrue(account.getCompanyId());
    }
    return account.getCompanyId() == null && jwt.getClaimAsString("company_id") == null;
  }

  private OAuth2TokenValidatorResult invalidToken(String description) {
    return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
  }
}
