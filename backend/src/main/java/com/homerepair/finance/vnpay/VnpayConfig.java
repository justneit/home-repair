package com.homerepair.finance.vnpay;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class VnpayConfig {

  private static final Logger log = LoggerFactory.getLogger(VnpayConfig.class);

  @Bean
  PaymentGateway paymentGateway(VnpayProperties properties, Clock clock) {
    if (properties.sandbox()) {
      if (properties.tmnCode().isBlank() || properties.hashSecret().isBlank()) {
        throw new IllegalStateException(
            "app.vnpay.mode=sandbox requires VNPAY_TMN_CODE and VNPAY_HASH_SECRET");
      }
      log.info("VNPay: using the official VNPay Sandbox");
      return new VnpaySandboxGateway(properties, clock);
    }
    log.warn("VNPay: no Sandbox credentials; using the local MOCK provider (development only)");
    return new MockVnpayGateway(properties, clock);
  }
}
