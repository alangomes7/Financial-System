package br.com.financial.user;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.RefreshTokenRepository;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  private final UserRepository userRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final AuditService auditService;

  public UserService(
      UserRepository userRepository,
      RefreshTokenRepository refreshTokenRepository,
      AuditService auditService) {
    this.userRepository = userRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.auditService = auditService;
  }

  @Transactional
  public UserActivationResponse activate(UUID id, UUID actorId) {
    return setActive(id, actorId, true);
  }

  @Transactional
  public UserActivationResponse deactivate(UUID id, UUID actorId) {
    return setActive(id, actorId, false);
  }

  private UserActivationResponse setActive(UUID id, UUID actorId, boolean active) {
    UserModel user =
        userRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
    user.setActive(active);
    userRepository.save(user);

    if (!active) {
      refreshTokenRepository.revokeActiveTokensForUser(id, LocalDateTime.now(ZoneOffset.UTC));
    }

    auditService.record(
        actorId,
        active ? AuditAction.USER_ACTIVATED : AuditAction.USER_DEACTIVATED,
        "USER",
        user.getId());
    return new UserActivationResponse(user.getId(), user.isActive());
  }
}
