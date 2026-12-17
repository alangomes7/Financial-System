package br.com.financial.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SensitiveDataMaskingLayoutTest {

  @Test
  void shouldMaskBearerTokensPasswordsAndDesktopTokensWhilePreservingSafeLogs() {
    String raw =
        "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.secret.sig | "
            + "X-Desktop-Token: deadbeef123456 | "
            + "{\"accountPassword\":\"MySecret123!\",\"refreshToken\":\"ref-999\"} | "
            + "companyId=11111111-2222-3333-4444-555555555555";

    String masked = SensitiveDataMaskingLayout.maskSensitiveData(raw);

    assertThat(masked).doesNotContain("eyJhbGciOiJIUzI1NiJ9.secret.sig");
    assertThat(masked).doesNotContain("deadbeef123456");
    assertThat(masked).doesNotContain("MySecret123!");
    assertThat(masked).doesNotContain("ref-999");
    assertThat(masked).contains("Bearer [REDACTED]");
    assertThat(masked).contains("X-Desktop-Token: [REDACTED]");
    assertThat(masked).contains("\"accountPassword\":\"[REDACTED]\"");
    assertThat(masked).contains("\"refreshToken\":\"[REDACTED]\"");
    assertThat(masked).contains("companyId=11111111-2222-3333-4444-555555555555");
  }
}
