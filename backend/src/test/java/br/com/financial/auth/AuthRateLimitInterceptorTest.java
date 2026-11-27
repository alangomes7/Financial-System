package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthRateLimitInterceptorTest {

  @Test
  void rejectsRequestsAboveThePerEndpointLimit() throws Exception {
    AuthRateLimitInterceptor interceptor = new AuthRateLimitInterceptor(2);
    MockHttpServletRequest request = request("POST", "/api/v1/auth/login", "192.0.2.1");
    HttpServletResponse response = new MockHttpServletResponse();

    assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
    assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
    assertThatThrownBy(() -> interceptor.preHandle(request, response, new Object()))
        .isInstanceOf(RateLimitExceededException.class)
        .satisfies(
            exception ->
                assertThat(((RateLimitExceededException) exception).getRetryAfterSeconds())
                    .isBetween(1, 60));
  }

  @Test
  void limitsOnlyPostRequestsAndKeepsClientAndEndpointBudgetsSeparate() throws Exception {
    AuthRateLimitInterceptor interceptor = new AuthRateLimitInterceptor(1);
    HttpServletResponse response = new MockHttpServletResponse();

    assertThat(
            interceptor.preHandle(
                request("GET", "/api/v1/auth/login", "192.0.2.1"), response, new Object()))
        .isTrue();
    assertThat(
            interceptor.preHandle(
                request("POST", "/api/v1/auth/login", "192.0.2.1"), response, new Object()))
        .isTrue();
    assertThat(
            interceptor.preHandle(
                request("POST", "/api/v1/auth/refresh", "192.0.2.1"), response, new Object()))
        .isTrue();
    assertThat(
            interceptor.preHandle(
                request("POST", "/api/v1/auth/login", "192.0.2.2"), response, new Object()))
        .isTrue();
  }

  private MockHttpServletRequest request(String method, String path, String remoteAddress) {
    MockHttpServletRequest request = new MockHttpServletRequest(method, path);
    request.setRemoteAddr(remoteAddress);
    return request;
  }
}
