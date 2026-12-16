package br.com.financial.auth.dto;

import br.com.financial.security.AccountType;
import java.util.UUID;

public record AuthTokenResponse(
    String accessToken,
    String refreshToken,
    String tokenType,
    long expiresIn,
    AccountType accountType,
    UUID accountId,
    UUID companyId,
    String email) {}
