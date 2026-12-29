package com.homerepair.matching;

import static org.assertj.core.api.Assertions.*;

import com.homerepair.matching.MatchingModel.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class MatchingModelTest {
  private static final Policy POLICY = new Policy(30, 25, 20, 15, 10, 5, 0, 30, 20, 0);

  private Evidence newcomer(long id) {
    return new Evidence(id, "Thợ", "Điện", null, null, null, null, 0, 0, 0, 0, 0, 0, false);
  }

  @Test
  void distanceUsesEarthRadiusAndShortestArc() {
    assertThat(MatchingModel.haversine(21, 105, 21, 105)).isZero();
    assertThat(MatchingModel.haversine(0, 179.5, 0, -179.5)).isCloseTo(111.195, within(0.001));
    assertThat(MatchingModel.haversine(0, 0, 0, 180)).isCloseTo(20015.087, within(0.001));
  }

  @Test
  void missingEvidenceIsOmitted() {
    var m = newcomer(1).score(POLICY);
    assertThat(m.distanceKm()).isNull();
    assertThat(m.rating()).isNull();
    assertThat(m.factors()).isEqualTo(new Factors(90, null, null, 100, 0));
    assertThat(m.score()).isEqualTo(76.36);
  }

  @Test
  void weightsAndNormalization() {
    var m = new Evidence(1, "A", "Điện", 2L, 1, 15, 4.0, 5, 10, 3, 20, 0, 1, false).score(POLICY);
    assertThat(m.factors()).isEqualTo(new Factors(100, 50.0, 85.0, 80, 50));
    assertThat(m.score()).isEqualTo(76.5);
    var over = new Evidence(2, "B", "Điện", null, null, 40, null, 0, 30, 4, 30, 10, 4, true);
    assertThat(over.score(POLICY).factors()).isEqualTo(new Factors(100, 0.0, 75.0, 35, 100));
    assertThat(over.score(new Policy(30, 25, 20, 15, 10, 5, 0, 30, 20, 4))).isNull();
  }

  @Test
  void topNMatchesFullOrderEvenWithTies() {
    var best =
        new Evidence(9, "A", "Điện", null, null, 0, 5.0, 5, 20, 3, 20, 0, 0, false).score(POLICY);
    var rows =
        Stream.of(
                newcomer(4).score(POLICY),
                newcomer(2).score(POLICY),
                best,
                newcomer(1).score(POLICY))
            .toList();
    assertThat(MatchingModel.rank(rows.stream(), 2))
        .extracting(Match::profileId)
        .containsExactly(9L, 1L);
    assertThat(MatchingModel.rank(rows.stream(), 0))
        .extracting(Match::profileId)
        .containsExactly(9L, 1L, 2L, 4L);
    assertThat(MatchingModel.rank(Stream.empty(), 5)).isEmpty();
  }

  @Test
  void weightValidationRequiresUsableFallback() {
    assertThat(POLICY.isValidWeights()).isTrue();
    assertThat(new Policy(0, 50, 50, 0, 0, 5, 0, 30, 20, 0).isValidWeights()).isFalse();
    assertThat(new Policy(31, 25, 20, 15, 10, 5, 0, 30, 20, 0).isValidWeights()).isFalse();
  }
}
