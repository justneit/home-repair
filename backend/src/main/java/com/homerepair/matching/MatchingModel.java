package com.homerepair.matching;

import jakarta.validation.constraints.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MatchingModel {
  private MatchingModel() {}

  public record Policy(
      @Min(0) @Max(100) int skill,
      @Min(0) @Max(100) int distance,
      @Min(0) @Max(100) int reputation,
      @Min(0) @Max(100) int availability,
      @Min(0) @Max(100) int experience,
      @Min(1) @Max(50) int topN,
      @Min(0) @Max(100) int minimum,
      @Min(1) @Max(500) int radiusKm,
      @Min(1) @Max(1000) int experienceJobs,
      @Min(0) @Max(1000) int maxJobs) {
    @com.fasterxml.jackson.annotation.JsonIgnore
    @AssertTrue(message = "Tổng trọng số phải bằng 100% và cần có tiêu chí luôn tính được.")
    public boolean isValidWeights() {
      return skill + distance + reputation + availability + experience == 100
          && skill + availability + experience > 0;
    }
  }

  public record Factors(
      double skill, Double distance, Double reputation, double availability, double experience) {}

  public record Match(
      long profileId,
      String name,
      String category,
      Long quotationId,
      Integer revision,
      double score,
      Factors factors,
      Double rating,
      int reviews,
      int completed,
      Integer distanceKm,
      List<String> reasons) {}

  public static final Comparator<Match> ORDER =
      Comparator.comparingDouble(Match::score).reversed().thenComparingLong(Match::profileId);

  // Quote comparison needs all scores (limit 0). For workers retain only the best N.
  static List<Match> rank(java.util.stream.Stream<Match> rows, int limit) {
    if (limit == 0) return rows.sorted(ORDER).toList();
    var best = new java.util.PriorityQueue<Match>(limit + 1, ORDER.reversed());
    rows.forEach(match -> {
      best.add(match);
      if (best.size() > limit) best.remove();
    });
    return best.stream().sorted(ORDER).toList();
  }

  static double haversine(double lat, double lon, double destLat, double destLon) {
    double a =
        Math.pow(Math.sin(Math.toRadians(destLat - lat) / 2), 2)
            + Math.cos(Math.toRadians(lat))
                * Math.cos(Math.toRadians(destLat))
                * Math.pow(Math.sin(Math.toRadians(destLon - lon) / 2), 2);
    return 12742 * Math.asin(Math.sqrt(Math.clamp(a, 0, 1)));
  }

  record Evidence(
      long id,
      String name,
      String category,
      Long quote,
      Integer revision,
      Integer km,
      Double rating,
      int reviews,
      int completed,
      int workmanship,
      int totalCompleted,
      int failures,
      int workload,
      boolean differentTime) {
    Match score(Policy p) {
      if (p.maxJobs() > 0 && workload >= p.maxJobs()) return null;
      double skill = 90 + 10 * Math.min(1, workmanship / 3.0);
      Double d = km == null ? null : 100 * Math.max(0, 1.0 - (double) km / p.radiusKm());
      int outcomes = totalCompleted + failures;
      Double r = null;
      if (outcomes + reviews > 0) {
        double performance = outcomes == 0 ? 0 : 100.0 * totalCompleted / outcomes;
        double confidence = 0.6 + 0.3 * reviews / (reviews + 5.0);
        r =
            outcomes == 0
                ? rating * 20
                : reviews == 0
                    ? performance
                    : confidence * rating * 20 + (1 - confidence) * performance;
      }
      double a = (differentTime ? 70.0 : 100.0) / (1 + 0.25 * workload);
      double e = Math.min(100, 100.0 * completed / p.experienceJobs());
      int weights =
          p.skill()
              + p.availability()
              + p.experience()
              + (d == null ? 0 : p.distance())
              + (r == null ? 0 : p.reputation());
      double total =
          (skill * p.skill()
                  + a * p.availability()
                  + e * p.experience()
                  + (d == null ? 0 : d * p.distance())
                  + (r == null ? 0 : r * p.reputation()))
              / weights;
      var reasons = new ArrayList<String>();
      reasons.add("Đã duyệt chuyên môn " + category + " và phục vụ khu vực của bạn");
      if (workmanship > 0)
        reasons.add(workmanship + " đánh giá tích cực về tay nghề trong dịch vụ này");
      if (differentTime) reasons.add("Đề nghị giờ khác với lịch mong muốn");
      else if (workload == 0) reasons.add("Không có ca khác đang giữ lịch");
      if (completed > 0) reasons.add("Đã hoàn thành " + completed + " việc cùng dịch vụ");
      return new Match(
          id,
          name,
          category,
          quote,
          revision,
          round(total),
          new Factors(round(skill), rounded(d), rounded(r), round(a), round(e)),
          rounded(rating),
          reviews,
          completed,
          km,
          reasons);
    }
  }

  private static double round(double value) {
    return Math.round(value * 100) / 100.0;
  }

  private static Double rounded(Double value) {
    return value == null ? null : round(value);
  }
}
