package br.com.financial.auth.service;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.ChangePasswordRequest;
import br.com.financial.auth.dto.CurrentUserResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.LogoutRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.auth.dto.UpdateOwnCredentialsRequest;
import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.common.exception.ForbiddenException;
import br.com.financial.common.exception.UnauthorizedException;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.entity.CompanyStatus;
import br.com.financial.company.repository.CompanyAccountRepository;
import br.com.financial.security.AccountType;
import br.com.financial.security.AuthenticatedPrincipal;
import br.com.financial.security.JwtTokenService;
import br.com.financial.security.TokenType;
import java.time.Clock;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

  private static final String TOKEN_TYPE_BEARER = "Bearer";

  private final CompanyAccountRepository companyAccountRepository;
  private final SystemAdminRepository systemAdminRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenService jwtTokenService;
  private final Clock clock;

  @Transactional
  public AuthTokenResponse login(LoginRequest request) {
    String normalizedEmail = normalizeEmail(request.email());
    return systemAdminRepository
        .findByEmailIgnoreCase(normalizedEmail)
        .map(admin -> authenticateAdmin(admin, request.password()))
        .orElseGet(
            () ->
                companyAccountRepository
                    .findByEmailIgnoreCase(normalizedEmail)
                    .map(account -> authenticateCompanyAccount(account, request.password()))
                    .orElseThrow(() -> new UnauthorizedException("Invalid email or password")));
  }

  @Transactional
  public AuthTokenResponse loginCompany(LoginRequest request) {
    String normalizedEmail = normalizeEmail(request.email());
    CompanyAccount account =
        companyAccountRepository
            .findByEmailIgnoreCase(normalizedEmail)
            .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
    return authenticateCompanyAccount(account, request.password());
  }

  @Transactional
  public AuthTokenResponse loginAdmin(LoginRequest request) {
    String normalizedEmail = normalizeEmail(request.email());
    SystemAdmin admin =
        systemAdminRepository
            .findByEmailIgnoreCase(normalizedEmail)
            .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
    return authenticateAdmin(admin, request.password());
  }

  private AuthTokenResponse authenticateCompanyAccount(CompanyAccount account, String rawPassword) {
    if (!passwordEncoder.matches(rawPassword, account.getPasswordHash())) {
      throw new UnauthorizedException("Invalid email or password");
    }

    ensureCompanyAccountActive(account);

    account.setLastLoginAt(clock.instant());
    companyAccountRepository.save(account);

    return issueTokens(toPrincipal(account));
  }

  private AuthTokenResponse authenticateAdmin(SystemAdmin admin, String rawPassword) {
    if (!passwordEncoder.matches(rawPassword, admin.getPasswordHash())) {
      throw new UnauthorizedException("Invalid email or password");
    }

    ensureAdminActive(admin);

    admin.setLastLoginAt(clock.instant());
    systemAdminRepository.save(admin);

    return issueTokens(toPrincipal(admin));
  }

  @Transactional(readOnly = true)
  public AuthTokenResponse refreshCompanyToken(RefreshTokenRequest request) {
    AuthenticatedPrincipal parsed =
        jwtTokenService.parseAndValidate(request.refreshToken(), TokenType.REFRESH);
    if (parsed.accountType() != AccountType.COMPANY_ACCOUNT) {
      throw new UnauthorizedException("Invalid refresh token for company account");
    }

    CompanyAccount account =
        companyAccountRepository
            .findWithCompanyById(parsed.accountId())
            .orElseThrow(() -> new UnauthorizedException("Company account not found"));

    if (account.getCompany() == null || !account.getCompany().getId().equals(parsed.companyId())) {
      throw new UnauthorizedException("Invalid refresh token");
    }

    ensureCompanyAccountActive(account);

    return issueTokens(toPrincipal(account));
  }

  @Transactional(readOnly = true)
  public AuthTokenResponse refreshAdminToken(RefreshTokenRequest request) {
    AuthenticatedPrincipal parsed =
        jwtTokenService.parseAndValidate(request.refreshToken(), TokenType.REFRESH);
    if (parsed.accountType() != AccountType.SYSTEM_ADMIN) {
      throw new UnauthorizedException("Invalid refresh token for administrator account");
    }

    SystemAdmin admin =
        systemAdminRepository
            .findById(parsed.accountId())
            .orElseThrow(() -> new UnauthorizedException("Administrator account not found"));

    ensureAdminActive(admin);

    return issueTokens(toPrincipal(admin));
  }

  @Transactional
  public void changeAdminPassword(
      AuthenticatedPrincipal principal, ChangePasswordRequest request) {
    if (principal == null || principal.accountType() != AccountType.SYSTEM_ADMIN) {
      throw new ForbiddenException("Only system administrators can change this password");
    }

    SystemAdmin admin =
        systemAdminRepository
            .findById(principal.accountId())
            .orElseThrow(() -> new UnauthorizedException("Administrator account not found"));

    ensureAdminActive(admin);

    if (!passwordEncoder.matches(request.currentPassword(), admin.getPasswordHash())) {
      throw new BadRequestException("Current password is incorrect");
    }

    if (passwordEncoder.matches(request.newPassword(), admin.getPasswordHash())) {
      throw new BadRequestException("New password must be different from current password");
    }

    admin.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    systemAdminRepository.save(admin);
  }

  @Transactional
  public CurrentUserResponse updateOwnCredentials(
      AuthenticatedPrincipal principal, UpdateOwnCredentialsRequest request) {
    if (principal == null) {
      throw new UnauthorizedException("Authentication is required");
    }

    String newEmail = normalizeEmail(request.email());
    boolean hasNewPassword =
        request.newPassword() != null && !request.newPassword().isBlank();
    if (request.newPassword() != null && request.newPassword().isBlank()) {
      throw new BadRequestException("New password must not be blank");
    }

    if (principal.accountType() == AccountType.SYSTEM_ADMIN) {
      SystemAdmin admin =
          systemAdminRepository
              .findById(principal.accountId())
              .orElseThrow(() -> new UnauthorizedException("Administrator account not found"));

      ensureAdminActive(admin);

      if (!passwordEncoder.matches(request.currentPassword(), admin.getPasswordHash())) {
        throw new BadRequestException("Current password is incorrect");
      }

      if (systemAdminRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, admin.getId())
          || companyAccountRepository.existsByEmailIgnoreCase(newEmail)) {
        throw new ConflictException("An account with this email already exists");
      }

      if (hasNewPassword) {
        if (passwordEncoder.matches(request.newPassword(), admin.getPasswordHash())) {
          throw new BadRequestException("New password must be different from current password");
        }
        admin.setPasswordHash(passwordEncoder.encode(request.newPassword()));
      }

      admin.setEmail(newEmail);
      admin = systemAdminRepository.save(admin);
      return new CurrentUserResponse(
          admin.getId(), AccountType.SYSTEM_ADMIN, null, admin.getEmail());
    }

    CompanyAccount account =
        companyAccountRepository
            .findWithCompanyById(principal.accountId())
            .orElseThrow(() -> new UnauthorizedException("Company account not found"));

    ensureCompanyAccountActive(account);

    if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
      throw new BadRequestException("Current password is incorrect");
    }

    if (companyAccountRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, account.getId())
        || systemAdminRepository.existsByEmailIgnoreCase(newEmail)) {
      throw new ConflictException("An account with this email already exists");
    }

    if (hasNewPassword) {
      if (passwordEncoder.matches(request.newPassword(), account.getPasswordHash())) {
        throw new BadRequestException("New password must be different from current password");
      }
      account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    account.setEmail(newEmail);
    account = companyAccountRepository.save(account);
    return new CurrentUserResponse(
        account.getId(),
        AccountType.COMPANY_ACCOUNT,
        account.getCompany().getId(),
        account.getEmail());
  }

  @Transactional
  public void changeCompanyPassword(
      AuthenticatedPrincipal principal, ChangePasswordRequest request) {
    if (principal == null || principal.accountType() != AccountType.COMPANY_ACCOUNT) {
      throw new ForbiddenException("Only company accounts can change this password");
    }

    CompanyAccount account =
        companyAccountRepository
            .findWithCompanyById(principal.accountId())
            .orElseThrow(() -> new UnauthorizedException("Company account not found"));

    ensureCompanyAccountActive(account);

    if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
      throw new BadRequestException("Current password is incorrect");
    }

    if (passwordEncoder.matches(request.newPassword(), account.getPasswordHash())) {
      throw new BadRequestException("New password must be different from current password");
    }

    account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    companyAccountRepository.save(account);
  }

  public CurrentUserResponse getCurrentUser(AuthenticatedPrincipal principal) {
    return new CurrentUserResponse(
        principal.accountId(), principal.accountType(), principal.companyId(), principal.email());
  }

  public void logout(String bearerHeader, LogoutRequest request) {
    if (bearerHeader != null && bearerHeader.startsWith("Bearer ")) {
      jwtTokenService.revokeIfValid(bearerHeader.substring("Bearer ".length()));
    }
    if (request != null && request.refreshToken() != null) {
      jwtTokenService.revokeIfValid(request.refreshToken());
    }
  }

  private AuthTokenResponse issueTokens(AuthenticatedPrincipal principal) {
    String accessToken = jwtTokenService.generateAccessToken(principal);
    String refreshToken = jwtTokenService.generateRefreshToken(principal);
    return new AuthTokenResponse(
        accessToken,
        refreshToken,
        TOKEN_TYPE_BEARER,
        jwtTokenService.getAccessTokenExpirationSeconds(),
        principal.accountType(),
        principal.accountId(),
        principal.companyId(),
        principal.email());
  }

  private static void ensureCompanyAccountActive(CompanyAccount account) {
    Company company = account.getCompany();
    if (!account.isEnabled()
        || company == null
        || company.getStatus() != CompanyStatus.ACTIVE) {
      throw new ForbiddenException("Company account is inactive or disabled");
    }
  }

  private static void ensureAdminActive(SystemAdmin admin) {
    if (!admin.isEnabled()) {
      throw new ForbiddenException("Administrator account is disabled");
    }
  }

  private static AuthenticatedPrincipal toPrincipal(CompanyAccount account) {
    return new AuthenticatedPrincipal(
        account.getId(),
        AccountType.COMPANY_ACCOUNT,
        account.getCompany().getId(),
        account.getEmail());
  }

  private static AuthenticatedPrincipal toPrincipal(SystemAdmin admin) {
    return new AuthenticatedPrincipal(
        admin.getId(), AccountType.SYSTEM_ADMIN, null, admin.getEmail());
  }

  private static String normalizeEmail(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }
}
