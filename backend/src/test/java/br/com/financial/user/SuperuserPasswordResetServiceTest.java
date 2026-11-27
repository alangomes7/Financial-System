package br.com.financial.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class SuperuserPasswordResetServiceTest {

  private final UserRepository userRepository = mock(UserRepository.class);
  private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
  private final SuperuserPasswordResetService service =
      new SuperuserPasswordResetService(userRepository, passwordEncoder);

  @Test
  void replacesOnlyTheSeededSuperuserPasswordWithAnEncodedValue() {
    UserModel user = userWithRoles("SUPERUSER", "ADMINISTRATOR");
    char[] password = "a-long-local-password".toCharArray();
    when(userRepository.findByEmailIgnoreCase("dev@financial.com")).thenReturn(Optional.of(user));
    when(passwordEncoder.encode(org.mockito.ArgumentMatchers.any(CharSequence.class)))
        .thenReturn("argon2-hash");

    service.resetPassword(password);

    assertThat(user.getPasswordHash()).isEqualTo("argon2-hash");
    verify(userRepository).save(user);
    verify(passwordEncoder).encode(org.mockito.ArgumentMatchers.any(CharSequence.class));
  }

  @Test
  void rejectsPasswordsOutsideTheSupportedLengthWithoutLookingUpTheUser() {
    assertThatThrownBy(() -> service.resetPassword("short".toCharArray()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Password must contain between 12 and 256 characters");
    verifyNoInteractions(userRepository, passwordEncoder);
  }

  @Test
  void doesNotChangeAnAccountThatIsNotTheSeededSuperuser() {
    UserModel user = userWithRoles("CUSTOMER");
    when(userRepository.findByEmailIgnoreCase("dev@financial.com")).thenReturn(Optional.of(user));

    assertThatThrownBy(() -> service.resetPassword("a-long-local-password".toCharArray()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("no password was changed");
    verifyNoInteractions(passwordEncoder);
  }

  private UserModel userWithRoles(String... roleNames) {
    Set<Role> roles =
        java.util.Arrays.stream(roleNames)
            .map(name -> new Role(UUID.randomUUID(), name))
            .collect(java.util.stream.Collectors.toSet());
    return new UserModel(
        UUID.randomUUID(),
        "Super User Developer",
        "dev@financial.com",
        "existing-hash",
        roles,
        true,
        LocalDateTime.now(),
        LocalDateTime.now());
  }
}
