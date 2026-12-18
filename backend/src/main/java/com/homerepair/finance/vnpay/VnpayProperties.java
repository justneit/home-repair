package com.homerepair.finance.vnpay;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * VNPay settings ({@code app.vnpay.*}). Credentials stay on the backend only.
 *
 * @param mode {@code auto} (sandbox when both credentials are set, otherwise mock), {@code sandbox}
 *     or {@code mock}. The mock provider is for development and automated tests only.
 * @param tmnCode merchant terminal code from the VNPay Sandbox registration
 * @param hashSecret merchant secret used for HMAC-SHA512 signatures
 * @param payUrl VNPay payment page
 * @param apiUrl VNPay merchant API (querydr, refund)
 * @param returnUrl frontend page VNPay redirects the browser to
 * @param expiry how long a payment link is valid
 * @param mockSecret signing secret of the mock provider when no hash secret is configured
 */
@ConfigurationProperties("app.vnpay")
public record VnpayProperties(
    @DefaultValue("auto") String mode,
    @DefaultValue("") String tmnCode,
    @DefaultValue("") String hashSecret,
    @DefaultValue("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html") String payUrl,
    @DefaultValue("https://sandbox.vnpayment.vn/merchant_webapi/api/transaction") String apiUrl,
    @DefaultValue("http://localhost:5173/payments/vnpay-return") String returnUrl,
    @DefaultValue("15m") Duration expiry,
    @DefaultValue("10s") Duration timeout,
    @DefaultValue("homivo-local-mock-secret") String mockSecret) {

  public boolean sandbox() {
    return switch (mode == null ? "auto" : mode.toLowerCase()) {
      case "sandbox" -> true;
      case "mock" -> false;
      default -> !tmnCode.isBlank() && !hashSecret.isBlank();
    };
  }

  /** The terminal code used in requests (a fixed placeholder for the mock provider). */
  public String terminal() {
    return sandbox() ? tmnCode : "HOMIVOMK";
  }

  public String secret() {
    return sandbox() ? hashSecret : mockSecret;
  }
}
