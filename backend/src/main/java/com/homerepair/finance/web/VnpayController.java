package com.homerepair.finance.web;

import com.homerepair.finance.payment.PaymentReturnService;
import com.homerepair.finance.payment.VnpayCallbacks;
import com.homerepair.finance.payment.VnpayCallbacks.IpnResponse;
import com.homerepair.finance.vnpay.MockVnpayGateway;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/vnpay")
@Tag(name = "VNPay", description = "IPN, return-page verification and the local mock checkout")
public class VnpayController {

  private static final Logger log = LoggerFactory.getLogger(VnpayController.class);

  public record MockCompletion(MockVnpayGateway.Outcome outcome, Boolean deliverIpn) {}

  private final VnpayCallbacks callbacks;
  private final PaymentReturnService returns;

  public VnpayController(VnpayCallbacks callbacks, PaymentReturnService returns) {
    this.callbacks = callbacks;
    this.returns = returns;
  }

  /**
   * Server-to-server notification from VNPay. Public (VNPay has no token); trusted only after the
   * HMAC-SHA512 signature, merchant, order and amount checks. Always answers HTTP 200 with the
   * response code VNPay expects.
   */
  @GetMapping("/ipn")
  @Operation(summary = "VNPay IPN (public; verified by signature)")
  public IpnResponse ipn(@RequestParam Map<String, String> params) {
    try {
      return callbacks.ipn(params);
    } catch (RuntimeException ex) {
      log.error("VNPay IPN for {} failed", params.get("vnp_TxnRef"), ex);
      return new IpnResponse("99", "Unknown error");
    }
  }

  @GetMapping("/return")
  @Operation(
      summary = "Verify the browser return and fetch the server-side result",
      description =
          "The return parameters are only displayed; the payment state comes from a verified IPN"
              + " or a server-side query to VNPay.")
  public PaymentReturnService.ReturnStatus returned(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam Map<String, String> params) {
    return returns.handle(principal, params);
  }

  @GetMapping("/transactions/{txnRef}")
  @Operation(summary = "State of an own payment attempt")
  public PaymentReturnService.ReturnStatus status(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable String txnRef) {
    return returns.status(principal, txnRef);
  }

  @PostMapping("/mock/{txnRef}/complete")
  @Operation(
      summary = "Mock provider only: finish the simulated checkout",
      description = "Returns 404 unless the MOCK provider is active. Never available in Sandbox.")
  public Map<String, String> completeMock(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable String txnRef,
      @RequestBody MockCompletion body) {
    return returns.completeMock(
        principal,
        txnRef,
        body.outcome() == null ? MockVnpayGateway.Outcome.SUCCESS : body.outcome(),
        body.deliverIpn() == null || body.deliverIpn());
  }
}
