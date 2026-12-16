package com.homerepair.quotation.service;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Quotation settings ({@code app.quotations.*}).
 *
 * @param commissionRate estimated platform commission on labor costs, e.g. {@code 0.10} for 10%
 *     ({@code APP_QUOTATION_COMMISSION_RATE}). Materials are never commissioned. Shown as an
 *     estimate only; no commission is deducted or collected yet.
 */
@Validated
@ConfigurationProperties("app.quotations")
public record QuotationProperties(
    @NotNull @DecimalMin("0") @DecimalMax("1") @DefaultValue("0.10") BigDecimal commissionRate) {

  /** The rate in basis points (1/100 of a percent), as stored on quotations. */
  public int commissionRateBps() {
    return commissionRate.movePointRight(4).setScale(0, RoundingMode.HALF_UP).intValueExact();
  }
}
