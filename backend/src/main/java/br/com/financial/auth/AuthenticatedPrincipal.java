package br.com.financial.auth;

import java.util.UUID;

public record AuthenticatedPrincipal(UUID accountId, AccountType accountType, UUID companyId) {}
