package com.homerepair.quotation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/** Body of submitting and editing a quotation. Amounts are whole VND. */
public record QuotationForm(
    @Schema(description = "Estimated labor cost (VND)", example = "350000")
        @NotNull(message = "Vui lòng nhập tiền công.")
        @Min(value = QuotationForm.MIN_LABOR, message = "Tiền công tối thiểu 10.000 ₫.")
        @Max(value = 500_000_000, message = "Tiền công tối đa 500.000.000 ₫.")
        Long laborCost,
    @Schema(description = "Estimated material or replacement part cost (VND); 0 if none")
        @Min(value = 0, message = "Chi phí vật tư không được âm.")
        @Max(value = 500_000_000, message = "Chi phí vật tư tối đa 500.000.000 ₫.")
        Long materialCost,
    @Schema(description = "Optional fee charged only if the customer declines the repair (VND)")
        @Min(value = 0, message = "Phí kiểm tra không được âm.")
        @Max(value = 5_000_000, message = "Phí kiểm tra tối đa 5.000.000 ₫.")
        Long inspectionFee,
    @Schema(example = "Thay ron cao su và siết lại đầu nối vòi, kiểm tra rò rỉ sau khi lắp.")
        @NotBlank(message = "Vui lòng mô tả cách xử lý.")
        @Size(min = 20, max = 2000, message = "Cách xử lý cần từ 20 đến 2000 ký tự.")
        String approach,
    @Schema(description = "Proposed date (Vietnam local date)", example = "2026-12-10")
        @NotNull(message = "Vui lòng chọn ngày hẹn.")
        LocalDate appointmentDate,
    @Schema(description = "Proposed time (Vietnam local time)", example = "09:00")
        @NotNull(message = "Vui lòng chọn giờ hẹn.")
        LocalTime appointmentTime,
    @Schema(description = "Estimated service duration in minutes", example = "90")
        @NotNull(message = "Vui lòng chọn thời gian thực hiện.")
        @Min(value = 15, message = "Thời gian thực hiện tối thiểu 15 phút.")
        @Max(value = 10_080, message = "Thời gian thực hiện tối đa 7 ngày.")
        Integer estimatedDurationMinutes,
    @Schema(example = "Tôi mang sẵn ron thay thế.")
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự.")
        String notes) {
  public static final long MIN_LABOR = 10_000;
}
