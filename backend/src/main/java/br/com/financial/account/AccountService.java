package br.com.financial.account;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.shared.exceptions.BusinessRuleException;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

  private final AccountRepository accountRepository;
  private final AuditService auditService;

  public AccountService(AccountRepository accountRepository, AuditService auditService) {
    this.accountRepository = accountRepository;
    this.auditService = auditService;
  }

  @Transactional(readOnly = true)
  public AccountResponseDto getAccountById(UUID id, UUID userId) {
    return (userId == null
            ? accountRepository.findById(id)
            : accountRepository.findByIdAndUserId(id, userId))
        .map(this::convertToDto)
        .orElseThrow(() -> new ResourceNotFoundException("Account not found with ID: " + id));
  }

  @Transactional(readOnly = true)
  public Page<AccountResponseDto> getAccounts(
      String accountNumber, Pageable pageable, UUID userId) {
    boolean hasAccountNumber = accountNumber != null && !accountNumber.isBlank();
    String normalizedAccountNumber = hasAccountNumber ? accountNumber.trim() : null;
    Page<AccountModel> accounts;
    if (userId == null) {
      accounts =
          hasAccountNumber
              ? accountRepository.findByAccountNumberContainingIgnoreCase(
                  normalizedAccountNumber, pageable)
              : accountRepository.findAll(pageable);
    } else {
      accounts =
          hasAccountNumber
              ? accountRepository.findByUserIdAndAccountNumberContainingIgnoreCase(
                  userId, normalizedAccountNumber, pageable)
              : accountRepository.findByUserId(userId, pageable);
    }
    return accounts.map(this::convertToDto);
  }

  @Transactional
  public AccountResponseDto createAccount(AccountRequestDto request, UUID actorId) {
    if (accountRepository.existsByAccountNumber(request.getAccountNumber())) {
      throw new BusinessRuleException("Account number already exists.");
    }

    AccountModel account = new AccountModel();
    account.setUserId(request.getUserId());
    account.setAccountNumber(request.getAccountNumber());
    account.setBalance(request.getBalance());

    AccountModel savedAccount = accountRepository.save(account);
    auditService.record(actorId, AuditAction.ACCOUNT_CREATED, "ACCOUNT", savedAccount.getId());
    return convertToDto(savedAccount);
  }

  @Transactional
  public AccountResponseDto updateAccount(UUID id, AccountRequestDto request, UUID actorId) {
    AccountModel account =
        accountRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Account not found with ID: " + id));

    if (!account.getAccountNumber().equals(request.getAccountNumber())
        && accountRepository.existsByAccountNumber(request.getAccountNumber())) {
      throw new BusinessRuleException("Account number already exists.");
    }

    account.setUserId(request.getUserId());
    account.setAccountNumber(request.getAccountNumber());
    account.setBalance(request.getBalance());

    AccountModel updatedAccount = accountRepository.save(account);
    auditService.record(actorId, AuditAction.ACCOUNT_UPDATED, "ACCOUNT", updatedAccount.getId());
    return convertToDto(updatedAccount);
  }

  @Transactional
  public void deleteAccount(UUID id, UUID actorId) {
    AccountModel account =
        accountRepository
            .findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Account not found with ID: " + id));

    accountRepository.delete(account);
    auditService.record(actorId, AuditAction.ACCOUNT_DELETED, "ACCOUNT", id);
  }

  private AccountResponseDto convertToDto(AccountModel model) {
    return new AccountResponseDto(
        model.getId(),
        model.getUserId(),
        model.getAccountNumber(),
        model.getBalance(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }
}
