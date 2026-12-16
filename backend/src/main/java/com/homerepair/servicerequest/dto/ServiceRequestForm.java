package com.homerepair.servicerequest.dto;

import com.homerepair.servicerequest.enums.ScheduleType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** JSON part {@code data} of the create and update requests. */
public record ServiceRequestForm(
    @Schema(
            description =
                "Random UUID generated once per draft. Required when creating; resubmitting the"
                    + " same value returns the already created request instead of a duplicate.",
            example = "3f1c8f9e-2b7a-4d1e-9a51-0c6b2f3d4e5a")
        @Pattern(
            regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
            message = "Mã yêu cầu không hợp lệ.")
        String clientRequestId,
    @Schema(example = "2") @NotNull(message = "Vui lòng chọn loại dịch vụ.") Long categoryId,
    @Schema(example = "Vòi nước bồn rửa bị rò rỉ")
        @NotBlank(message = "Vui lòng nhập tiêu đề.")
        @Size(min = 5, max = 120, message = "Tiêu đề cần từ 5 đến 120 ký tự.")
        String title,
    @Schema(
            example =
                "Vòi nước ở bồn rửa chén bị rỉ nước liên tục, đã thử siết lại nhưng không hết.")
        @NotBlank(message = "Vui lòng mô tả vấn đề.")
        @Size(min = 20, max = 2000, message = "Mô tả cần từ 20 đến 2000 ký tự.")
        String description,
    @Schema(
            description =
                "Saved address of the customer to copy into the request. Required when creating;"
                    + " when updating, null keeps the request's current address.",
            example = "5")
        Long addressId,
    @NotNull(message = "Vui lòng chọn thời gian mong muốn.") ScheduleType scheduleType,
    @Schema(description = "Required for SPECIFIC (Vietnam local date)", example = "2026-12-10")
        LocalDate preferredDate,
    @Schema(description = "Required for SPECIFIC (Vietnam local time)", example = "09:30")
        LocalTime preferredTime,
    @Schema(description = "Optional reference budget in VND", example = "500000")
        @Min(value = 10_000, message = "Ngân sách tối thiểu 10.000 ₫.")
        @Max(value = 500_000_000, message = "Ngân sách tối đa 500.000.000 ₫.")
        Long estimatedBudget,
    @Schema(description = "Update only: ids of existing attachments to remove") @Size(max = 20)
        List<Long> removedAttachmentIds) {}
