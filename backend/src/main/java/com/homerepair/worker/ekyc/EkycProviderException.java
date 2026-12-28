package com.homerepair.worker.ekyc;

/** The provider could not be used. Messages never contain keys or personal data. */
class EkycProviderException extends RuntimeException {
  private final boolean retryable;

  EkycProviderException(String message, boolean retryable) {
    super(message);
    this.retryable = retryable;
  }

  boolean retryable() {
    return retryable;
  }
}
