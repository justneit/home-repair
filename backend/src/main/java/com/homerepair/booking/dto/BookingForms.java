package com.homerepair.booking.dto;

import com.homerepair.booking.enums.ClosureReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/** Request bodies of the booking APIs. */
public final class BookingForms {

  private BookingForms() {}

  /** A required reason (cancellation, no-show, dispute, decline, issue report). */
  public record Reason(
      @Schema(example = "Tôi có việc đột xuất, không thể ở nhà vào giờ hẹn.")
          @NotBlank(message = "Vui lòng cho biết lý do.")
          @Size(min = 5, max = 500, message = "Lý do cần từ 5 đến 500 ký tự.")
          String reason) {}

  /** An optional note, e.g. when rejecting a proposal. */
  public record Decision(@Size(max = 500, message = "Ghi chú tối đa 500 ký tự.") String note) {}

  /** Revised price proposed by the worker after inspection. Amounts are whole VND. */
  public record Adjustment(
      @Schema(example = "450000")
          @NotNull(message = "Vui lòng nhập tiền công.")
          @Min(value = 10_000, message = "Tiền công tối thiểu 10.000 ₫.")
          @Max(value = 500_000_000, message = "Tiền công tối đa 500.000.000 ₫.")
          Long laborCost,
      @Schema(example = "250000")
          @NotNull(message = "Vui lòng nhập chi phí vật tư (0 nếu không có).")
          @Min(value = 0, message = "Chi phí vật tư không được âm.")
          @Max(value = 500_000_000, message = "Chi phí vật tư tối đa 500.000.000 ₫.")
          Long materialCost,
      @Schema(example = "Ống nước bị nứt thêm một đoạn trong tường, cần thay 2 m ống và co nối.")
          @NotBlank(message = "Vui lòng giải thích lý do điều chỉnh.")
          @Size(min = 10, max = 1000, message = "Lý do điều chỉnh cần từ 10 đến 1000 ký tự.")
          String reason) {}

  /** A new appointment (Vietnam local date and time); the duration stays the same. */
  public record Reschedule(
      @Schema(example = "2026-12-12") @NotNull(message = "Vui lòng chọn ngày mới.") LocalDate date,
      @Schema(example = "14:00") @NotNull(message = "Vui lòng chọn giờ mới.") LocalTime time,
      @Schema(example = "Tôi bận họp buổi sáng, xin dời sang chiều.")
          @NotBlank(message = "Vui lòng cho biết lý do đổi lịch.")
          @Size(min = 5, max = 500, message = "Lý do cần từ 5 đến 500 ký tự.")
          String reason) {}

  /** Worker termination: {@code UNABLE_TO_REPAIR} or {@code ADJUSTMENT_REJECTED}. */
  public record Termination(
      @NotNull(message = "Vui lòng chọn lý do dừng dịch vụ.") ClosureReason type,
      @NotBlank(message = "Vui lòng mô tả lý do.")
          @Size(min = 5, max = 500, message = "Lý do cần từ 5 đến 500 ký tự.")
          String reason) {}

  /** JSON part {@code data} of a completion report. */
  public record Completion(
      @Schema(example = "Đã thay ron và siết lại đầu nối, chạy thử 15 phút không còn rò rỉ.")
          @NotBlank(message = "Vui lòng mô tả công việc đã thực hiện.")
          @Size(min = 20, max = 2000, message = "Mô tả công việc cần từ 20 đến 2000 ký tự.")
          String workSummary,
      @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự.") String notes,
      @Schema(example = "Bảo hành 3 tháng cho phần ống đã thay.")
          @Size(max = 500, message = "Thông tin bảo hành tối đa 500 ký tự.")
          String warrantyInfo) {}
}
