package br.com.financial.auth;

import java.nio.CharBuffer;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemAdminBootstrapService {

  private static final int MIN_PASSWORD_LENGTH = 12;
  private static final int MAX_PASSWORD_LENGTH = 256;

  private final AuthAccountRepository authAccountRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final PasswordEncoder passwordEncoder;

  public SystemAdminBootstrapService(
      AuthAccountRepository authAccountRepository,
      RefreshTokenRepository refreshTokenRepository,
      PasswordEncoder passwordEncoder) {
    this.authAccountRepository = authAccountRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.passwordEncoder = passwordEncoder;
  }

  @Transactional
  public AuthAccountModel upsertSystemAdmin(String email, String displayName, char[] password) {
    String normalizedEmail = normalizeRequired(email, "Email is required").toLowerCase();
    String normalizedName = normalizeRequired(displayName, "Display name is required");
    validatePassword(password);

    Optional<AuthAccountModel> existing =
        authAccountRepository.findByEmailIgnoreCase(normalizedEmail);
    String passwordHash = passwordEncoder.encode(CharBuffer.wrap(password));

    if (existing.isPresent()) {
      AuthAccountModel account = existing.get();
      if (account.getAccountType() != AccountType.SYSTEM_ADMINISTRATOR) {
        throw new IllegalStateException(
            "Email belongs to a COMPANY account and cannot be promoted to SYSTEM_ADMINISTRATOR");
      }
      account.setDisplayName(normalizedName);
      account.setPasswordHash(passwordHash);
      account.setActive(true);
      AuthAccountModel saved = authAccountRepository.save(account);
      refreshTokenRepository.revokeActiveTokensForAccount(
          saved.getId(), LocalDateTime.now(ZoneOffset.UTC));
      return saved;
    }

    AuthAccountModel created =
        new AuthAccountModel(
            AccountType.SYSTEM_ADMINISTRATOR,
            null,
            normalizedName,
            normalizedEmail,
            passwordHash,
            true);
    return authAccountRepository.save(created);
  }

  @Transactional
  public boolean bootstrapInitialFromEnvIfEmpty(String email, String displayName, char[] password) {
    if (authAccountRepository.countByAccountType(AccountType.SYSTEM_ADMINISTRATOR) > 0) {
      return false;
    }
    upsertSystemAdmin(email, displayName, password);
    return true;
  }

  @Transactional(readOnly = true)
  public void verifyProductionSafety() {
    authAccountRepository
        .findByEmailIgnoreCase("dev@financial.com")
        .filter(AuthAccountModel::isActive)
        .ifPresent(
            ignored -> {
              throw new IllegalStateException(
                  "Active development account dev@financial.com is prohibited in production");
            });
  }

  private String normalizeRequired(String value, String message) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(message);
    }
    return value.trim();
  }

  private void validatePassword(char[] password) {
    if (password == null
        || password.length < MIN_PASSWORD_LENGTH
        || password.length > MAX_PASSWORD_LENGTH) {
      throw new IllegalArgumentException("Password must contain between 12 and 256 characters");
    }
  }
}
