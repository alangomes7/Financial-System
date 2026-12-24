package br.com.financial.security;

import br.com.financial.admin.entity.SystemAdmin;
import br.com.financial.admin.repository.SystemAdminRepository;
import br.com.financial.common.exception.UnauthorizedException;
import br.com.financial.common.response.ApiErrorResponse;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.entity.CompanyStatus;
import br.com.financial.company.repository.CompanyAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final String BEARER_PREFIX = "Bearer ";

  private final JwtTokenService jwtTokenService;
  private final SystemAdminRepository systemAdminRepository;
  private final CompanyAccountRepository companyAccountRepository;
  private final ObjectMapper objectMapper;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String uri = request.getRequestURI();
    if ("POST".equalsIgnoreCase(request.getMethod())
        && ("/api/auth/logout".equals(uri) || "/api/admin/auth/logout".equals(uri))) {
      filterChain.doFilter(request, response);
      return;
    }

    String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
      filterChain.doFilter(request, response);
      return;
    }

    String token = authHeader.substring(BEARER_PREFIX.length()).trim();
    try {
      AuthenticatedPrincipal parsed = jwtTokenService.parseAndValidate(token, TokenType.ACCESS);
      AuthenticatedPrincipal verified;
      SimpleGrantedAuthority authority;

      if (parsed.accountType() == AccountType.SYSTEM_ADMIN) {
        SystemAdmin admin =
            systemAdminRepository
                .findById(parsed.accountId())
                .orElseThrow(() -> new UnauthorizedException("Administrator account not found"));
        if (!admin.isEnabled()) {
          throw new UnauthorizedException("Administrator account is disabled");
        }
        TenantContext.clear();
        verified =
            new AuthenticatedPrincipal(
                admin.getId(), AccountType.SYSTEM_ADMIN, null, admin.getEmail());
        authority = new SimpleGrantedAuthority("ROLE_SYSTEM_ADMIN");
      } else {
        CompanyAccount account =
            companyAccountRepository
                .findWithCompanyById(parsed.accountId())
                .orElseThrow(() -> new UnauthorizedException("Company account not found"));
        Company company = account.getCompany();
        if (!account.isEnabled()
            || company == null
            || company.getStatus() != CompanyStatus.ACTIVE
            || !company.getId().equals(parsed.companyId())) {
          throw new UnauthorizedException("Company account is inactive or disabled");
        }
        TenantContext.setCurrentCompanyId(company.getId());
        verified =
            new AuthenticatedPrincipal(
                account.getId(), AccountType.COMPANY_ACCOUNT, company.getId(), account.getEmail());
        authority = new SimpleGrantedAuthority("ROLE_COMPANY_ACCOUNT");
      }

      UsernamePasswordAuthenticationToken authentication =
          new UsernamePasswordAuthenticationToken(verified, null, List.of(authority));
      authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
      SecurityContextHolder.getContext().setAuthentication(authentication);

      filterChain.doFilter(request, response);
    } catch (UnauthorizedException ex) {
      SecurityContextHolder.clearContext();
      TenantContext.clear();
      writeUnauthorizedResponse(request, response, ex.getMessage());
    } finally {
      TenantContext.clear();
    }
  }

  private void writeUnauthorizedResponse(
      HttpServletRequest request, HttpServletResponse response, String message) throws IOException {
    response.setStatus(HttpStatus.UNAUTHORIZED.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    ApiErrorResponse body =
        ApiErrorResponse.of(
            HttpStatus.UNAUTHORIZED.value(),
            HttpStatus.UNAUTHORIZED.getReasonPhrase(),
            message,
            request.getRequestURI());
    objectMapper.writeValue(response.getOutputStream(), body);
  }
}
