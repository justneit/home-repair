package com.homerepair.finance.web;

import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.admin.AdminFinanceService;
import com.homerepair.finance.payment.DisputeService;
import com.homerepair.finance.payment.PaymentTxn;
import com.homerepair.finance.payment.PaymentViews.DisputeView;
import com.homerepair.finance.payment.PaymentViews.RefundView;
import com.homerepair.finance.payment.RefundService;
import com.homerepair.finance.payment.VnpayCallbacks;
import com.homerepair.finance.payout.BankAccountService;
import com.homerepair.finance.payout.SettlementService;
import com.homerepair.finance.payout.WithdrawalService;
import com.homerepair.finance.policy.FinancePolicy;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceActors;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Financial administration. There is no endpoint that sets a balance: corrections are compensating
 * ledger entries with a mandatory reason, and every action is audited.
 */
@RestController
@RequestMapping("/api/v1/admin/finance")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin finance", description = "Payments, wallets, payouts, refunds and policy")
public class AdminFinanceController {

  public record Note(String note) {}

  public record CashResolution(Boolean paid, String reason) {}

  public record Freeze(Boolean frozen, String reason) {}

  public record DepositRefund(Long amount, String reason) {}

  public record BankReview(Boolean approve, String note) {}

  public record WithdrawalDecision(WithdrawalService.Decision decision, String note) {}

  public record RefundCreate(Long commissionableAmount, Long materialAmount, String reason) {}

  public record RefundResolution(Boolean completed, String note) {}

  public record BookingResolution(
      Long laborCost, Long materialCost, Boolean inspectionOnly, String note) {}

  public record SettlementRun(int settled) {}

  private final FinanceActors actors;
  private final AdminFinanceService admin;
  private final FinancePolicyService policies;
  private final WithdrawalService withdrawals;
  private final BankAccountService banks;
  private final RefundService refunds;
  private final DisputeService disputes;
  private final SettlementService settlement;
  private final VnpayCallbacks callbacks;

  public AdminFinanceController(
      FinanceActors actors,
      AdminFinanceService admin,
      FinancePolicyService policies,
      WithdrawalService withdrawals,
      BankAccountService banks,
      RefundService refunds,
      DisputeService disputes,
      SettlementService settlement,
      VnpayCallbacks callbacks) {
    this.actors = actors;
    this.admin = admin;
    this.policies = policies;
    this.withdrawals = withdrawals;
    this.banks = banks;
    this.refunds = refunds;
    this.disputes = disputes;
    this.settlement = settlement;
    this.callbacks = callbacks;
  }

  // --- overview & integrity ----------------------------------------------------------------------

  @GetMapping("/overview")
  public AdminFinanceService.Overview overview(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return admin.overview();
  }

  @GetMapping("/integrity")
  @Operation(summary = "Ledger integrity check (balanced entries, cached balances, debts)")
  public AdminFinanceService.Integrity integrity(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return admin.integrity();
  }

  // --- payments ----------------------------------------------------------------------------------

  @GetMapping("/payments")
  public PageResponse<AdminFinanceService.PaymentRow> payments(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String method,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    actors.admin(p);
    return admin.payments(
        WorkerFinanceController.blankToNull(status),
        WorkerFinanceController.blankToNull(method),
        q,
        page,
        size);
  }

  @GetMapping("/payments/{invoiceId}")
  public AdminFinanceService.PaymentDetail payment(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long invoiceId) {
    actors.admin(p);
    return admin.payment(invoiceId);
  }

  @PostMapping("/payments/{invoiceId}/cash-resolution")
  @Operation(summary = "Resolve a cash discrepancy: confirm the full payment or reject it")
  public AdminFinanceService.PaymentDetail resolveCash(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long invoiceId,
      @RequestBody CashResolution body) {
    admin.resolveCash(actors.admin(p), invoiceId, Boolean.TRUE.equals(body.paid()), body.reason());
    return admin.payment(invoiceId);
  }

  @PostMapping("/payments/{invoiceId}/refunds")
  @Operation(
      summary = "Refund (part of) a paid invoice",
      description =
          "Commission is reversed proportionally to the refunded commissionable amount. Online"
              + " refunds are sent to VNPay immediately after the refund is recorded.")
  public RefundView createRefund(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long invoiceId,
      @RequestBody RefundCreate body) {
    var user = actors.admin(p);
    long id =
        admin.createRefund(
            user,
            invoiceId,
            new RefundService.Request(
                body.commissionableAmount() == null ? 0 : body.commissionableAmount(),
                body.materialAmount() == null ? 0 : body.materialAmount(),
                body.reason()));
    return executeIfOnline(id, user.getId());
  }

  @GetMapping("/reconciliation")
  @Operation(summary = "Unresolved, expired or excess online attempts")
  public List<PaymentTxn> reconciliation(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return admin.reconciliation();
  }

  @PostMapping("/reconciliation/{txnId}")
  @Operation(summary = "Query VNPay for one attempt and apply the verified result")
  public PaymentTxn reconcile(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long txnId) {
    actors.admin(p);
    return callbacks.reconcile(txnId);
  }

  @GetMapping("/provider-events")
  public List<AdminFinanceService.ProviderEvent> providerEvents(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam String txnRef) {
    actors.admin(p);
    return admin.providerEvents(txnRef);
  }

  // --- wallets -----------------------------------------------------------------------------------

  @GetMapping("/wallets")
  public PageResponse<AdminFinanceService.WalletRow> wallets(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "false") boolean restricted,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    actors.admin(p);
    return admin.wallets(q, restricted, page, size);
  }

  @GetMapping("/wallets/{id}")
  public AdminFinanceService.WalletDetail wallet(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    actors.admin(p);
    return admin.wallet(id);
  }

  @PostMapping("/wallets/{id}/adjustments")
  @Operation(summary = "Compensating correction (never a balance overwrite); reason required")
  public AdminFinanceService.WalletDetail adjust(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminFinanceService.Adjustment body) {
    return admin.adjust(actors.admin(p), id, body);
  }

  @PostMapping("/wallets/{id}/status")
  public AdminFinanceService.WalletDetail freeze(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody Freeze body) {
    return admin.setFrozen(actors.admin(p), id, Boolean.TRUE.equals(body.frozen()), body.reason());
  }

  @PostMapping("/wallets/{id}/deposit-refunds")
  @Operation(summary = "Refund unused deposit funds (simulated payout)")
  public AdminFinanceService.WalletDetail refundDeposit(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody DepositRefund body) {
    return admin.refundDeposit(
        actors.admin(p), id, body.amount() == null ? 0 : body.amount(), body.reason());
  }

  @GetMapping("/debts")
  public List<AdminFinanceService.DebtRow> debts(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(defaultValue = "false") boolean overdue) {
    actors.admin(p);
    return admin.debts(overdue);
  }

  @GetMapping("/deposits")
  public List<AdminFinanceService.DepositRow> deposits(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String status) {
    actors.admin(p);
    return admin.deposits(WorkerFinanceController.blankToNull(status));
  }

  // --- settlement --------------------------------------------------------------------------------

  @GetMapping("/settlements")
  public List<AdminFinanceService.EarningRow> settlements(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String status) {
    actors.admin(p);
    return admin.earnings(WorkerFinanceController.blankToNull(status));
  }

  @PostMapping("/settlements/run")
  @Operation(summary = "Run the (idempotent) settlement job now")
  public SettlementRun runSettlement(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return new SettlementRun(settlement.run());
  }

  // --- bank accounts & withdrawals ---------------------------------------------------------------

  @GetMapping("/bank-accounts")
  public List<BankAccountService.BankAccount> bankAccounts(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String status) {
    actors.admin(p);
    return banks.list(WorkerFinanceController.blankToNull(status));
  }

  @PostMapping("/bank-accounts/{id}/review")
  public BankAccountService.BankAccount reviewBank(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody BankReview body) {
    var user = actors.admin(p);
    return banks.review(user.getId(), id, Boolean.TRUE.equals(body.approve()), body.note());
  }

  @GetMapping("/withdrawals")
  public List<WithdrawalService.Withdrawal> withdrawals(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String status) {
    actors.admin(p);
    return withdrawals.list(WorkerFinanceController.blankToNull(status));
  }

  @GetMapping("/withdrawals/{id}")
  @Operation(summary = "Withdrawal with the full (unmasked) bank account snapshot")
  public WithdrawalService.Withdrawal withdrawal(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    actors.admin(p);
    return withdrawals.get(id, true);
  }

  @PostMapping("/withdrawals/{id}/decision")
  @Operation(summary = "Approve, reject, process, mark paid/failed/uncertain (simulated payout)")
  public WithdrawalService.Withdrawal decide(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody WithdrawalDecision body) {
    var user = actors.admin(p);
    return withdrawals.decide(user.getId(), id, body.decision(), body.note());
  }

  // --- refunds & disputes ------------------------------------------------------------------------

  @GetMapping("/refunds")
  public List<RefundView> refunds(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String status) {
    actors.admin(p);
    return refunds.list(WorkerFinanceController.blankToNull(status));
  }

  @PostMapping("/refunds/{id}/execute")
  @Operation(summary = "Send a pending, failed or uncertain online refund to VNPay")
  public RefundView executeRefund(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    var user = actors.admin(p);
    return refunds.execute(id, user.getId());
  }

  @PostMapping("/refunds/{id}/resolution")
  @Operation(summary = "Resolve a cash or uncertain refund manually (note required)")
  public RefundView resolveRefund(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody RefundResolution body) {
    var user = actors.admin(p);
    refunds.resolve(id, Boolean.TRUE.equals(body.completed()), user.getId(), body.note());
    return refunds.view(id);
  }

  @GetMapping("/disputes")
  public List<DisputeView> disputes(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String status) {
    actors.admin(p);
    return disputes.list(WorkerFinanceController.blankToNull(status));
  }

  @GetMapping("/disputes/{id}")
  public DisputeView dispute(@AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    actors.admin(p);
    return disputes.get(id);
  }

  @PostMapping("/disputes/{id}/resolution")
  public DisputeView resolveDispute(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody DisputeService.Resolution body) {
    var user = actors.admin(p);
    Long refundId = disputes.resolve(user.getId(), user, id, body);
    if (refundId != null) executeIfOnline(refundId, user.getId());
    return disputes.get(id);
  }

  @GetMapping("/disputed-bookings")
  @Operation(summary = "Bookings in DISPUTED status (completion disagreements) awaiting a decision")
  public List<Map<String, Object>> disputedBookings(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return admin.disputedBookings();
  }

  @PostMapping("/disputed-bookings/{bookingId}/resolution")
  @Operation(summary = "Fix the final amount of a disputed booking (zero waives the payment)")
  public List<Map<String, Object>> resolveBooking(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long bookingId,
      @RequestBody BookingResolution body) {
    admin.resolveBookingDispute(
        actors.admin(p),
        bookingId,
        body.laborCost() == null ? -1 : body.laborCost(),
        body.materialCost() == null ? 0 : body.materialCost(),
        Boolean.TRUE.equals(body.inspectionOnly()),
        body.note());
    return admin.disputedBookings();
  }

  // --- policy & audit ----------------------------------------------------------------------------

  @GetMapping("/policy")
  public FinancePolicy policy(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return policies.current();
  }

  @GetMapping("/policy/history")
  public List<FinancePolicy> policyHistory(@AuthenticationPrincipal AuthenticatedUser p) {
    actors.admin(p);
    return policies.history();
  }

  @PutMapping("/policy")
  @Operation(
      summary = "Publish a new policy version",
      description = "Applies to new bookings only; confirmed bookings keep their recorded rate.")
  public FinancePolicy changePolicy(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestBody FinancePolicyService.Change body) {
    var user = actors.admin(p);
    return policies.change(user.getId(), body);
  }

  @GetMapping("/audit")
  public PageResponse<AdminFinanceService.AuditRow> audit(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String targetType,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "30") int size) {
    actors.admin(p);
    return admin.audit(WorkerFinanceController.blankToNull(targetType), page, size);
  }

  private RefundView executeIfOnline(long refundId, long adminId) {
    RefundView view = refunds.view(refundId);
    if ("VNPAY".equals(view.method()) && "PENDING".equals(view.status())) {
      return refunds.execute(refundId, adminId);
    }
    return view;
  }
}
