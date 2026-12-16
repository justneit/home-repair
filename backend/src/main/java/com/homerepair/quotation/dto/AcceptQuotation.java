package com.homerepair.quotation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AcceptQuotation(
    @Schema(
            description =
                "Revision of the quotation the customer reviewed. If the worker edited it since,"
                    + " the acceptance is rejected with 409 QUOTATION_CHANGED.",
            example = "1")
        @NotNull
        @Min(1)
        Integer revision) {}
