package br.com.financial.security;

import java.util.UUID;

public record AuthenticatedPrincipal(
    UUID accountId, AccountType accountType, UUID companyId, String email) {}
