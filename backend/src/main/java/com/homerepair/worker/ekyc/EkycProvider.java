package com.homerepair.worker.ekyc;

import com.homerepair.storage.FileKind;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Reads the identity card and compares it with the face photo taken in the form. */
interface EkycProvider {

  /**
   * @throws EkycProviderException if the service could not be used; unusable images are reported in
   *     the evidence instead
   */
  Evidence check(Request request);

  record Media(byte[] content, FileKind kind) {}

  /** The declared data is only used by the mock provider; it is never sent to a real one. */
  record Request(Declared declared, Media idCardFront, Media idCardBack, Media facePhoto) {}

  record Declared(long workerProfileId, String fullName, LocalDate dateOfBirth) {}

  /**
   * @param front null if the front could not be read
   * @param backRecognized whether the second image is the back of an identity card
   */
  record Evidence(IdCard front, boolean backRecognized, Authenticity card, Face face) {}

  /**
   * Values printed on the card; null if not readable.
   *
   * @param noExpiry the card states that it never expires
   */
  record IdCard(
      String number,
      String fullName,
      LocalDate dateOfBirth,
      LocalDate expiryDate,
      boolean noExpiry,
      boolean lowConfidence) {}

  /**
   * @param genuine whether the photo shows a physical card; null means no answer
   * @param suspicious signs of a copied, damaged or edited card
   * @param sidesDiffer front and back belong to different cards
   */
  record Authenticity(Boolean genuine, boolean suspicious, boolean sidesDiffer) {}

  /** Null means the provider gave no answer, e.g. because the photo was too blurred. */
  record Face(Boolean live, boolean needsReview, Boolean match, BigDecimal similarity) {}
}
