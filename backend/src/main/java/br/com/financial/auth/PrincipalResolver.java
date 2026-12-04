package br.com.financial.auth;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class PrincipalResolver {

  public AuthenticatedPrincipal resolve(Authentication authentication) {
    if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
      throw new AccessDeniedException("Authenticated JWT principal is required");
    }

    UUID accountId;
    AccountType accountType;
    UUID companyId = null;
    try {
      accountId = UUID.fromString(jwt.getSubject());
      String rawType = jwt.getClaimAsString("account_type");
      if (rawType == null || rawType.isBlank()) {
        throw new AccessDeniedException("Missing account_type claim");
      }
      accountType = AccountType.valueOf(rawType);
      String rawCompanyId = jwt.getClaimAsString("company_id");
      if (rawCompanyId != null && !rawCompanyId.isBlank()) {
        companyId = UUID.fromString(rawCompanyId);
      }
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new AccessDeniedException("Invalid authentication principal claims");
    }

    return new AuthenticatedPrincipal(accountId, accountType, companyId);
  }

  public AuthenticatedPrincipal requireCompany(Authentication authentication) {
    AuthenticatedPrincipal principal = resolve(authentication);
    if (principal.accountType() != AccountType.COMPANY || principal.companyId() == null) {
      throw new AccessDeniedException("Company account access is required");
    }
    return principal;
  }

  public AuthenticatedPrincipal requireSystemAdmin(Authentication authentication) {
    AuthenticatedPrincipal principal = resolve(authentication);
    if (principal.accountType() != AccountType.SYSTEM_ADMINISTRATOR
        || principal.companyId() != null) {
      throw new AccessDeniedException("System administrator access is required");
    }
    return principal;
  }
}
