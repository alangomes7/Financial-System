package br.com.financial.user;

import java.nio.CharBuffer;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SuperuserPasswordResetService {

  private static final String SUPERUSER_EMAIL = "dev@financial.com";
  private static final int MIN_PASSWORD_LENGTH = 12;
  private static final int MAX_PASSWORD_LENGTH = 256;

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  public SuperuserPasswordResetService(
      UserRepository userRepository, PasswordEncoder passwordEncoder) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
  }

  @Transactional
  public void resetPassword(char[] password) {
    if (password == null
        || password.length < MIN_PASSWORD_LENGTH
        || password.length > MAX_PASSWORD_LENGTH) {
      throw new IllegalArgumentException("Password must contain between 12 and 256 characters");
    }

    UserModel superuser =
        userRepository
            .findByEmailIgnoreCase(SUPERUSER_EMAIL)
            .filter(
                user ->
                    user.getRoles().stream().anyMatch(role -> "SUPERUSER".equals(role.getName())))
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "The seeded developer superuser was not found; no password was changed"));

    superuser.setPasswordHash(passwordEncoder.encode(CharBuffer.wrap(password)));
    userRepository.save(superuser);
  }
}
