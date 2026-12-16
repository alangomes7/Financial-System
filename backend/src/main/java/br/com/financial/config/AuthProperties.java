package br.com.financial.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.auth")
public class AuthProperties {

  private String jwtSecret;
  private String issuer = "financial-system";
  private long accessTokenExpirationSeconds = 3600L;
  private long refreshTokenExpirationSeconds = 604800L;
}
