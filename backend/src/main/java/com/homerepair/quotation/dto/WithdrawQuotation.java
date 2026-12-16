package com.homerepair.quotation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record WithdrawQuotation(
    @Schema(example = "Lịch của tôi đã kín vào ngày này.")
        @Size(max = 500, message = "Lý do tối đa 500 ký tự.")
        String reason) {}
