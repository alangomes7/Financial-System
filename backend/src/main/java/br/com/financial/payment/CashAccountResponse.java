package br.com.financial.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CashAccountResponse(
    UUID id,
    String name,
    CashAccountType channelType,
    String bankName,
    String branchNumber,
    String accountNumber,
    String pixKey,
    BigDecimal openingBalance,
    boolean active,
    Instant createdAt,
    Instant updatedAt) {

  public static CashAccountResponse from(CashAccountModel model) {
    return new CashAccountResponse(
        model.getId(),
        model.getName(),
        model.getChannelType(),
        model.getBankName(),
        model.getBranchNumber(),
        model.getAccountNumber(),
        model.getPixKey(),
        model.getOpeningBalance(),
        model.isActive(),
        model.getCreatedAt(),
        model.getUpdatedAt());
  }
}
