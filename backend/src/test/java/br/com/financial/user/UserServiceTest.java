package br.com.financial.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.RefreshTokenRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserServiceTest {

  private final UserRepository userRepository = mock(UserRepository.class);
  private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
  private final AuditService auditService = mock(AuditService.class);
  private final UserService userService =
      new UserService(userRepository, refreshTokenRepository, auditService);
  private final UUID actorId = UUID.randomUUID();

  @Test
  void activatesUserWithoutRestoringRevokedSessions() {
    UUID id = UUID.randomUUID();
    UserModel user = user(id, false);
    when(userRepository.findById(id)).thenReturn(Optional.of(user));

    UserActivationResponse response = userService.activate(id, actorId);

    assertThat(response).isEqualTo(new UserActivationResponse(id, true));
    verify(userRepository).save(user);
    verifyNoInteractions(refreshTokenRepository);
    verify(auditService).record(actorId, AuditAction.USER_ACTIVATED, "USER", id);
  }

  @Test
  void deactivatesUserAndRevokesAllActiveRefreshSessions() {
    UUID id = UUID.randomUUID();
    UserModel user = user(id, true);
    when(userRepository.findById(id)).thenReturn(Optional.of(user));

    UserActivationResponse response = userService.deactivate(id, actorId);

    assertThat(response).isEqualTo(new UserActivationResponse(id, false));
    verify(userRepository).save(user);
    verify(refreshTokenRepository)
        .revokeActiveTokensForUser(
            org.mockito.ArgumentMatchers.eq(id),
            org.mockito.ArgumentMatchers.any(LocalDateTime.class));
    verify(auditService).record(actorId, AuditAction.USER_DEACTIVATED, "USER", id);
  }

  private UserModel user(UUID id, boolean active) {
    return new UserModel(
        id,
        "Test User",
        "test@example.com",
        "password-hash",
        Set.of(new Role(UUID.randomUUID(), "CUSTOMER")),
        active,
        LocalDateTime.now(),
        LocalDateTime.now());
  }
}
