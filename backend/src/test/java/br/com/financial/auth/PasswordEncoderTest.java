package br.com.financial.auth;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.shared.config.PasswordEncoderConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordEncoderTest {

  private final PasswordEncoder passwordEncoder =
      new PasswordEncoderConfiguration().passwordEncoder();

  @Test
  void encodesPasswordsWithArgon2idAndVerifiesThem() {
    String password = "correct horse battery staple";

    String encodedPassword = passwordEncoder.encode(password);

    assertThat(encodedPassword).startsWith("$argon2id$");
    assertThat(encodedPassword).isNotEqualTo(password);
    assertThat(passwordEncoder.matches(password, encodedPassword)).isTrue();
    assertThat(passwordEncoder.matches("wrong password", encodedPassword)).isFalse();
  }
}
