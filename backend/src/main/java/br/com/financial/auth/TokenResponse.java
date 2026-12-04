package br.com.financial.auth;

public record TokenResponse(
    String tokenType,
    String accessToken,
    long expiresIn,
    String refreshToken,
    AuthenticatedAccountResponse account) {
  @Override
  public String toString() {
    return "TokenResponse[tokenType="
        + tokenType
        + ", accessToken=[REDACTED], expiresIn="
        + expiresIn
        + ", refreshToken=[REDACTED], account="
        + account
        + "]";
  }
}
