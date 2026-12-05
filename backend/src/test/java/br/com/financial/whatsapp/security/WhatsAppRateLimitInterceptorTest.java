package br.com.financial.whatsapp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.auth.RateLimitExceededException;
import br.com.financial.whatsapp.config.WhatsAppProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class WhatsAppRateLimitInterceptorTest {

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void isolatesRateLimitBudgetsByCompanyAndSkipsGetRequests() {
    WhatsAppProperties props = new WhatsAppProperties();
    props.setRateLimitRequestsPerMinute(2);
    WhatsAppRateLimitInterceptor interceptor = new WhatsAppRateLimitInterceptor(props);
    MockHttpServletResponse response = new MockHttpServletResponse();

    setCompanyJwt("11111111-1111-1111-1111-111111111111");
    assertThat(
            interceptor.preHandle(
                new MockHttpServletRequest("GET", "/api/v1/whatsapp/messages"),
                response,
                new Object()))
        .isTrue();
    assertThat(
            interceptor.preHandle(
                new MockHttpServletRequest("POST", "/api/v1/whatsapp/messages/text"),
                response,
                new Object()))
        .isTrue();
    assertThat(
            interceptor.preHandle(
                new MockHttpServletRequest("POST", "/api/v1/whatsapp/messages/text"),
                response,
                new Object()))
        .isTrue();
    assertThatThrownBy(
            () ->
                interceptor.preHandle(
                    new MockHttpServletRequest("POST", "/api/v1/whatsapp/messages/text"),
                    response,
                    new Object()))
        .isInstanceOf(RateLimitExceededException.class);

    setCompanyJwt("22222222-2222-2222-2222-222222222222");
    assertThat(
            interceptor.preHandle(
                new MockHttpServletRequest("POST", "/api/v1/whatsapp/messages/text"),
                response,
                new Object()))
        .isTrue();
  }

  private static void setCompanyJwt(String companyId) {
    Jwt jwt =
        Jwt.withTokenValue("tok")
            .header("alg", "none")
            .subject("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa")
            .claim("company_id", companyId)
            .claim("account_type", "COMPANY")
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
  }
}
