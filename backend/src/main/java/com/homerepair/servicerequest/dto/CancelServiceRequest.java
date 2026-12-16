package com.homerepair.servicerequest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelServiceRequest(
    @Schema(example = "Tôi đã tự sửa được.")
        @NotBlank(message = "Vui lòng cho biết lý do hủy.")
        @Size(min = 5, max = 500, message = "Lý do hủy cần từ 5 đến 500 ký tự.")
        String reason) {}
