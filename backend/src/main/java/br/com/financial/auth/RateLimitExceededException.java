package br.com.financial.auth;

public class RateLimitExceededException extends RuntimeException {

  private final int retryAfterSeconds;

  public RateLimitExceededException(int retryAfterSeconds) {
    super("Too many authentication requests");
    this.retryAfterSeconds = retryAfterSeconds;
  }

  public int getRetryAfterSeconds() {
    return retryAfterSeconds;
  }
}
