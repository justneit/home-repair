package com.homerepair.worker.enums;

/** Files attached to a verification application. */
public enum DocumentType {
  PROFILE_PHOTO,
  ID_CARD_FRONT,
  ID_CARD_BACK,
  PORTRAIT,
  /** Taken with the camera for the automated identity check; required while eKYC is enabled. */
  FACE_PHOTO,
  /** No longer collected; only on applications submitted before the face photo replaced it. */
  FACE_VIDEO,
  /** Optional professional certificate; several are allowed. */
  CERTIFICATE;

  public boolean isRequired() {
    return this != CERTIFICATE && this != FACE_PHOTO && this != FACE_VIDEO;
  }
}
