package com.homerepair.worker.enums;

/** Files attached to a verification application. */
public enum DocumentType {
  PROFILE_PHOTO,
  ID_CARD_FRONT,
  ID_CARD_BACK,
  PORTRAIT,
  /** Optional professional certificate; several are allowed. */
  CERTIFICATE;

  public boolean isRequired() {
    return this != CERTIFICATE;
  }
}
