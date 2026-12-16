package br.com.financial.auth.dto;

import br.com.financial.security.AccountType;
import java.util.UUID;

public record CurrentUserResponse(
    UUID accountId, AccountType accountType, UUID companyId, String email) {}
