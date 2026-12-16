package br.com.financial.common.exception;

import org.springframework.http.HttpStatus;

public class TenantContextMissingException extends ApiException {

  public TenantContextMissingException(String message) {
    super(HttpStatus.FORBIDDEN, message);
  }
}
