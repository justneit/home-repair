package com.homerepair.worker.ekyc;

import com.homerepair.worker.ekyc.EkycProvider.Authenticity;
import com.homerepair.worker.ekyc.EkycProvider.Declared;
import com.homerepair.worker.ekyc.EkycProvider.Evidence;
import com.homerepair.worker.ekyc.EkycProvider.Face;
import com.homerepair.worker.ekyc.EkycProvider.IdCard;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Compares the evidence with the data the worker declared. */
final class EkycEvaluator {
  private EkycEvaluator() {}

  static Set<EkycIssue> evaluate(
      Declared declared, Evidence evidence, boolean usedByAnotherWorker, LocalDate today) {
    Set<EkycIssue> issues = EnumSet.noneOf(EkycIssue.class);
    card(declared, evidence.front(), today, issues);
    if (!evidence.backRecognized()) issues.add(EkycIssue.ID_BACK_UNREADABLE);
    if (usedByAnotherWorker) issues.add(EkycIssue.ID_USED_BY_ANOTHER_WORKER);
    authenticity(evidence.card(), issues);
    face(evidence.face(), issues);
    return issues;
  }

  static EkycOutcome outcome(Collection<EkycIssue> issues) {
    return issues.stream().map(EkycIssue::outcome).max(Enum::compareTo).orElse(EkycOutcome.PASS);
  }

  private static void card(Declared declared, IdCard card, LocalDate today, Set<EkycIssue> issues) {
    if (card == null
        || card.number() == null
        || card.fullName() == null
        || card.dateOfBirth() == null) {
      issues.add(EkycIssue.ID_FRONT_UNREADABLE);
    }
    if (card == null) return;
    if (card.lowConfidence()) issues.add(EkycIssue.LOW_OCR_CONFIDENCE);
    if (card.fullName() != null
        && !normalize(card.fullName()).equals(normalize(declared.fullName()))) {
      issues.add(EkycIssue.NAME_MISMATCH);
    }
    if (card.dateOfBirth() != null && !card.dateOfBirth().equals(declared.dateOfBirth())) {
      issues.add(EkycIssue.DATE_OF_BIRTH_MISMATCH);
    }
    if (card.expiryDate() != null) {
      if (card.expiryDate().isBefore(today)) issues.add(EkycIssue.ID_EXPIRED);
    } else if (!card.noExpiry()) {
      issues.add(EkycIssue.EXPIRY_UNKNOWN);
    }
  }

  private static void authenticity(Authenticity card, Set<EkycIssue> issues) {
    if (card.genuine() == null) {
      issues.add(EkycIssue.ID_GENUINENESS_UNKNOWN);
    } else if (!card.genuine()) {
      issues.add(EkycIssue.ID_NOT_GENUINE);
    }
    if (card.suspicious()) issues.add(EkycIssue.ID_SUSPICIOUS);
    if (card.sidesDiffer()) issues.add(EkycIssue.ID_SIDES_DIFFER);
  }

  private static void face(Face face, Set<EkycIssue> issues) {
    if (face.live() == null) {
      issues.add(EkycIssue.FACE_PHOTO_UNUSABLE);
    } else if (!face.live()) {
      issues.add(EkycIssue.NOT_LIVE);
    } else if (face.needsReview()) {
      issues.add(EkycIssue.LIVENESS_UNCERTAIN);
    }
    if (face.match() == null) {
      issues.add(EkycIssue.FACE_NOT_COMPARED);
    } else if (!face.match()) {
      issues.add(EkycIssue.FACE_MISMATCH);
    }
  }

  /** Upper case without diacritics: accounts may be registered as "Tran Van Tho". */
  static String normalize(String value) {
    return Normalizer.normalize(value, Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .replace('đ', 'd')
        .replace('Đ', 'D')
        .toUpperCase(Locale.ROOT)
        .trim()
        .replaceAll("\\s+", " ");
  }
}
