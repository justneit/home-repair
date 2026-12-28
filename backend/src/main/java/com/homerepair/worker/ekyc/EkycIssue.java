package com.homerepair.worker.ekyc;

/** Why a check did not pass. Each issue leads at least to the given outcome. */
public enum EkycIssue {
  ID_FRONT_UNREADABLE(EkycOutcome.REVIEW),
  ID_BACK_UNREADABLE(EkycOutcome.REVIEW),
  LOW_OCR_CONFIDENCE(EkycOutcome.REVIEW),
  NAME_MISMATCH(EkycOutcome.REVIEW),
  DATE_OF_BIRTH_MISMATCH(EkycOutcome.REVIEW),
  EXPIRY_UNKNOWN(EkycOutcome.REVIEW),
  ID_EXPIRED(EkycOutcome.FAIL),
  ID_USED_BY_ANOTHER_WORKER(EkycOutcome.FAIL),
  ID_NOT_GENUINE(EkycOutcome.FAIL),
  ID_GENUINENESS_UNKNOWN(EkycOutcome.REVIEW),
  ID_SUSPICIOUS(EkycOutcome.REVIEW),
  ID_SIDES_DIFFER(EkycOutcome.REVIEW),
  FACE_PHOTO_UNUSABLE(EkycOutcome.REVIEW),
  LIVENESS_UNCERTAIN(EkycOutcome.REVIEW),
  NOT_LIVE(EkycOutcome.FAIL),
  FACE_NOT_COMPARED(EkycOutcome.REVIEW),
  FACE_MISMATCH(EkycOutcome.FAIL);

  private final EkycOutcome outcome;

  EkycIssue(EkycOutcome outcome) {
    this.outcome = outcome;
  }

  public EkycOutcome outcome() {
    return outcome;
  }
}
