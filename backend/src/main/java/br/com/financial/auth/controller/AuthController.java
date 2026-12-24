package br.com.financial.auth.controller;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.CurrentUserResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.dto.LogoutRequest;
import br.com.financial.auth.dto.RefreshTokenRequest;
import br.com.financial.auth.service.AuthService;
import br.com.financial.security.AuthenticatedPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

  private final AuthService authService;

  @PostMapping("/login")
  public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
    return ResponseEntity.ok(authService.login(request));
  }

  @PostMapping("/refresh")
  public ResponseEntity<AuthTokenResponse> refresh(
      @Valid @RequestBody RefreshTokenRequest request) {
    return ResponseEntity.ok(authService.refreshCompanyToken(request));
  }

  @GetMapping("/me")
  public ResponseEntity<CurrentUserResponse> me(
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return ResponseEntity.ok(authService.getCurrentUser(principal));
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
      @RequestBody(required = false) LogoutRequest request) {
    authService.logout(authorization, request);
    return ResponseEntity.noContent().build();
  }
}
