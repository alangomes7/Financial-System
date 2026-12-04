package br.com.financial.auth;

import java.util.UUID;

public record AuthenticatedAccountResponse(
    UUID id, AccountType accountType, UUID companyId, String displayName, String email) {}
