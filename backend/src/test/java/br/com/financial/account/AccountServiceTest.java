package br.com.financial.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class AccountServiceTest {

  private final AccountRepository accountRepository = mock(AccountRepository.class);
  private final AuditService auditService = mock(AuditService.class);
  private final AccountService accountService = new AccountService(accountRepository, auditService);
  private final UUID actorId = UUID.randomUUID();

  @Test
  void customerAccountSearchUsesOwnerScopedRepositoryQuery() {
    UUID userId = UUID.randomUUID();
    var pageable = PageRequest.of(0, 20);
    when(accountRepository.findByUserIdAndAccountNumberContainingIgnoreCase(
            userId, "123", pageable))
        .thenReturn(new PageImpl<>(List.of(), pageable, 0));

    var result = accountService.getAccounts(" 123 ", pageable, userId);

    assertThat(result.getTotalElements()).isZero();
    verify(accountRepository)
        .findByUserIdAndAccountNumberContainingIgnoreCase(userId, "123", pageable);
  }

  @Test
  void accountCreationRecordsAuditEventForCreatedResource() {
    UUID resourceId = UUID.randomUUID();
    AccountModel created = account(resourceId, "12345");
    when(accountRepository.save(any(AccountModel.class))).thenReturn(created);

    accountService.createAccount(request("12345"), actorId);

    verify(auditService).record(actorId, AuditAction.ACCOUNT_CREATED, "ACCOUNT", resourceId);
  }

  @Test
  void accountUpdateRecordsAuditEventForUpdatedResource() {
    UUID resourceId = UUID.randomUUID();
    AccountModel existing = account(resourceId, "12345");
    when(accountRepository.findById(resourceId)).thenReturn(Optional.of(existing));
    when(accountRepository.existsByAccountNumber("54321")).thenReturn(false);
    when(accountRepository.save(existing)).thenReturn(existing);

    accountService.updateAccount(resourceId, request("54321"), actorId);

    verify(auditService).record(actorId, AuditAction.ACCOUNT_UPDATED, "ACCOUNT", resourceId);
  }

  @Test
  void accountDeletionRecordsAuditEventForDeletedResource() {
    UUID resourceId = UUID.randomUUID();
    AccountModel existing = account(resourceId, "12345");
    when(accountRepository.findById(resourceId)).thenReturn(Optional.of(existing));

    accountService.deleteAccount(resourceId, actorId);

    verify(accountRepository).delete(existing);
    verify(auditService).record(actorId, AuditAction.ACCOUNT_DELETED, "ACCOUNT", resourceId);
  }

  private AccountModel account(UUID id, String accountNumber) {
    AccountModel model = new AccountModel();
    model.setId(id);
    model.setUserId(UUID.randomUUID());
    model.setAccountNumber(accountNumber);
    model.setBalance(BigDecimal.ZERO);
    return model;
  }

  private AccountRequestDto request(String accountNumber) {
    AccountRequestDto request = new AccountRequestDto();
    request.setUserId(UUID.randomUUID());
    request.setAccountNumber(accountNumber);
    request.setBalance(BigDecimal.TEN);
    return request;
  }
}
