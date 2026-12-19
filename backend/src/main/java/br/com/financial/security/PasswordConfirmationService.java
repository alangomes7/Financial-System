package br.com.financial.security;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.common.exception.UnauthorizedException;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.repository.CompanyAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class PasswordConfirmationService {

  private final CompanyAccountRepository companyAccountRepository;
  private final SystemAdminRepository systemAdminRepository;
  private final PasswordEncoder passwordEncoder;

  public AuthenticatedPrincipal verifyCurrentUserPassword(String rawPassword) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !(authentication.getPrincipal() instanceof AuthenticatedPrincipal principal)) {
      throw new UnauthorizedException("Authentication required");
    }

    if (!StringUtils.hasText(rawPassword)) {
      throw new UnauthorizedException("Password confirmation is required");
    }

    String passwordHash;
    if (principal.accountType() == AccountType.SYSTEM_ADMIN) {
      SystemAdmin admin =
          systemAdminRepository
              .findById(principal.accountId())
              .orElseThrow(() -> new UnauthorizedException("Authenticated account not found"));
      passwordHash = admin.getPasswordHash();
    } else {
      CompanyAccount account =
          companyAccountRepository
              .findById(principal.accountId())
              .orElseThrow(() -> new UnauthorizedException("Authenticated account not found"));
      passwordHash = account.getPasswordHash();
    }

    if (!passwordEncoder.matches(rawPassword, passwordHash)) {
      throw new UnauthorizedException("Invalid password");
    }

    return principal;
  }
}
