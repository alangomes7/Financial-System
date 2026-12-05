package br.com.financial.shared.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {

  @Value("${app.security.require-https:false}")
  private boolean requireHttps;

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    http.cors(Customizer.withDefaults())
        .csrf(csrf -> csrf.disable())
        .headers(
            headers ->
                headers.httpStrictTransportSecurity(
                    hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000)))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/api/v1/health/**",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/api/v1/auth/company/login",
                        "/api/v1/auth/admin/login",
                        "/api/v1/auth/refresh",
                        "/api/v1/auth/logout",
                        "/api/v1/webhooks/whatsapp",
                        "/api/v1/whatsapp/webhook",
                        "/api/whatsapp/webhook")
                    .permitAll()
                    .requestMatchers("/api/v1/admin/**")
                    .hasRole("SYSTEM_ADMINISTRATOR")
                    .requestMatchers(
                        "/api/v1/company",
                        "/api/v1/company/**",
                        "/api/v1/customers/**",
                        "/api/v1/products/**",
                        "/api/v1/fiscal/**",
                        "/api/v1/sales/**",
                        "/api/v1/finance/**",
                        "/api/v1/notifications/**",
                        "/api/v1/reminders/**",
                        "/api/v1/whatsapp/**",
                        "/api/whatsapp/**",
                        "/api/v1/reports/**")
                    .hasRole("COMPANY")
                    .anyRequest()
                    .denyAll())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .oauth2ResourceServer(
            oauth2 ->
                oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));

    if (requireHttps) {
      http.requiresChannel(channel -> channel.anyRequest().requiresSecure());
    }

    return http.build();
  }

  @Bean
  public JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(
        jwt -> {
          String accountType = jwt.getClaimAsString("account_type");
          if (accountType == null || accountType.isBlank()) {
            return List.of();
          }
          return List.of(new SimpleGrantedAuthority("ROLE_" + accountType));
        });
    return converter;
  }
}
