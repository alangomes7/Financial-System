package br.com.financial.shared.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SecurityConfig {

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    http.cors(Customizer.withDefaults())
        .csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/api/v1/health/**",
                        "/actuator/health/**",
                        "/actuator/info",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/api/v1/auth/login",
                        "/api/v1/auth/refresh",
                        "/api/v1/auth/logout")
                    .permitAll()
                    .requestMatchers("/api/v1/users/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers(HttpMethod.PUT, "/api/v1/company")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers("/api/v1/customers/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers("/api/v1/suppliers/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers("/api/v1/products/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers("/api/v1/sales/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers("/api/v1/finance/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .requestMatchers(HttpMethod.GET, "/api/v1/accounts/**")
                    .hasAnyRole("ADMINISTRATOR", "CUSTOMER", "SUPERUSER")
                    .requestMatchers("/api/v1/accounts/**")
                    .hasAnyRole("ADMINISTRATOR", "SUPERUSER")
                    .anyRequest()
                    .authenticated())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .oauth2ResourceServer(
            oauth2 ->
                oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));

    return http.build();
  }

  @Bean
  public JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
    authoritiesConverter.setAuthoritiesClaimName("roles");
    authoritiesConverter.setAuthorityPrefix("ROLE_");

    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
    return converter;
  }
}
