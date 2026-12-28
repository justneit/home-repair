package com.homerepair.worker.ekyc;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.worker.ekyc.EkycProvider.Authenticity;
import com.homerepair.worker.ekyc.EkycProvider.Declared;
import com.homerepair.worker.ekyc.EkycProvider.Evidence;
import com.homerepair.worker.ekyc.EkycProvider.Face;
import com.homerepair.worker.ekyc.EkycProvider.IdCard;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EkycEvaluatorTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
  private static final LocalDate BORN = LocalDate.of(1990, 5, 20);
  private static final Declared DECLARED = new Declared(1, "Do Van Tho", BORN);
  private static final Authenticity GOOD_CARD = new Authenticity(true, false, false);
  private static final Face GOOD_FACE = new Face(true, false, true, new BigDecimal("95"));

  @Test
  void passesIgnoringCaseAndDiacritics() {
    var issues =
        EkycEvaluator.evaluate(
            DECLARED,
            new Evidence(card("ĐỖ  VĂN THỌ", BORN, TODAY), true, GOOD_CARD, GOOD_FACE),
            false,
            TODAY);
    assertThat(issues).isEmpty();
    assertThat(EkycEvaluator.outcome(issues)).isEqualTo(EkycOutcome.PASS);
  }

  @Test
  void differingOrUnreadableDataNeedsReview() {
    var differing =
        EkycEvaluator.evaluate(
            DECLARED,
            new Evidence(card("LE VAN B", BORN.plusDays(1), null), true, GOOD_CARD, GOOD_FACE),
            false,
            TODAY);
    assertThat(differing)
        .containsExactly(
            EkycIssue.NAME_MISMATCH, EkycIssue.DATE_OF_BIRTH_MISMATCH, EkycIssue.EXPIRY_UNKNOWN);
    assertThat(EkycEvaluator.outcome(differing)).isEqualTo(EkycOutcome.REVIEW);

    var unreadable =
        EkycEvaluator.evaluate(
            DECLARED,
            new Evidence(
                null, false, new Authenticity(null, true, true), new Face(null, false, null, null)),
            false,
            TODAY);
    assertThat(unreadable)
        .containsExactly(
            EkycIssue.ID_FRONT_UNREADABLE,
            EkycIssue.ID_BACK_UNREADABLE,
            EkycIssue.ID_GENUINENESS_UNKNOWN,
            EkycIssue.ID_SUSPICIOUS,
            EkycIssue.ID_SIDES_DIFFER,
            EkycIssue.FACE_PHOTO_UNUSABLE,
            EkycIssue.FACE_NOT_COMPARED);
    assertThat(EkycEvaluator.outcome(unreadable)).isEqualTo(EkycOutcome.REVIEW);
  }

  @Test
  void strongSignalsFail() {
    var issues =
        EkycEvaluator.evaluate(
            DECLARED,
            new Evidence(
                card("DO VAN THO", BORN, TODAY.minusDays(1)),
                true,
                new Authenticity(false, false, false),
                new Face(false, false, false, BigDecimal.TEN)),
            true,
            TODAY);
    assertThat(issues)
        .containsExactly(
            EkycIssue.ID_EXPIRED,
            EkycIssue.ID_USED_BY_ANOTHER_WORKER,
            EkycIssue.ID_NOT_GENUINE,
            EkycIssue.NOT_LIVE,
            EkycIssue.FACE_MISMATCH);
    assertThat(EkycEvaluator.outcome(issues)).isEqualTo(EkycOutcome.FAIL);
  }

  private static IdCard card(String name, LocalDate born, LocalDate expiry) {
    return new IdCard("001090000001", name, born, expiry, false, false);
  }
}
