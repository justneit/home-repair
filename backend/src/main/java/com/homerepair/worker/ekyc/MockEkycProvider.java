package com.homerepair.worker.ekyc;

import java.math.BigDecimal;

/**
 * Simulated results for development without VNPT credentials. Looks at no image at all, so the
 * admin page marks these results as simulated.
 */
class MockEkycProvider implements EkycProvider {
  private final EkycOutcome outcome;

  MockEkycProvider(EkycOutcome outcome) {
    this.outcome = outcome;
  }

  @Override
  public Evidence check(Request request) {
    Declared declared = request.declared();
    var card =
        new IdCard(
            "%012d".formatted(declared.workerProfileId()),
            outcome == EkycOutcome.REVIEW ? "NGUOI KHAC" : declared.fullName(),
            declared.dateOfBirth(),
            null,
            true,
            false);
    boolean match = outcome != EkycOutcome.FAIL;
    return new Evidence(
        card,
        true,
        new Authenticity(true, false, false),
        new Face(true, false, match, new BigDecimal(match ? "97.50" : "21.30")));
  }
}
