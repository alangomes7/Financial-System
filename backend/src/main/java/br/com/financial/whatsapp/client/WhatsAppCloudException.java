package br.com.financial.whatsapp.client;

public class WhatsAppCloudException extends RuntimeException {

  private final boolean transientError;
  private final boolean ambiguousOutcome;
  private final int httpStatus;

  public WhatsAppCloudException(
      String message, boolean transientError, boolean ambiguousOutcome, int httpStatus) {
    super(message);
    this.transientError = transientError;
    this.ambiguousOutcome = ambiguousOutcome;
    this.httpStatus = httpStatus;
  }

  public WhatsAppCloudException(
      String message,
      boolean transientError,
      boolean ambiguousOutcome,
      int httpStatus,
      Throwable cause) {
    super(message, cause);
    this.transientError = transientError;
    this.ambiguousOutcome = ambiguousOutcome;
    this.httpStatus = httpStatus;
  }

  public boolean isTransientError() {
    return transientError;
  }

  public boolean isAmbiguousOutcome() {
    return ambiguousOutcome;
  }

  public int getHttpStatus() {
    return httpStatus;
  }
}
