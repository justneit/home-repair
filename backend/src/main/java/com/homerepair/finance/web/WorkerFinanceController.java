package com.homerepair.finance.web;

import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.payment.PaymentService;
import com.homerepair.finance.payment.PaymentService.Side;
import com.homerepair.finance.payment.PaymentViews.InvoiceView;
import com.homerepair.finance.payout.BankAccountService;
import com.homerepair.finance.payout.DepositService;
import com.homerepair.finance.payout.WithdrawalService;
import com.homerepair.finance.support.FinanceActors;
import com.homerepair.finance.wallet.DebtBook;
import com.homerepair.finance.wallet.WalletService;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/worker")
@SecurityRequirement(name = "bearerAuth")
@Tag(
    name = "Worker wallet",
    description =
        "Wallet balances, ledger history, debts, deposits (VNPay), bank account and simulated"
            + " withdrawals. Balances only change through ledger entries.")
public class WorkerFinanceController {

  public record Amount(Long amount) {}

  public record Reason(String reason) {}

  public record WalletView(
      WalletService.Summary summary,
      BankAccountService.BankAccount bankAccount,
      List<DepositService.Deposit> deposits,
      List<WithdrawalService.Withdrawal> withdrawals) {}

  private final FinanceActors actors;
  private final WalletService wallets;
  private final BankAccountService banks;
  private final DepositService deposits;
  private final WithdrawalService withdrawals;
  private final PaymentService payments;

  public WorkerFinanceController(
      FinanceActors actors,
      WalletService wallets,
      BankAccountService banks,
      DepositService deposits,
      WithdrawalService withdrawals,
      PaymentService payments) {
    this.actors = actors;
    this.wallets = wallets;
    this.banks = banks;
    this.deposits = deposits;
    this.withdrawals = withdrawals;
    this.payments = payments;
  }

  @GetMapping("/wallet")
  @Operation(summary = "Balances, capacity, restrictions, bank account, deposits and withdrawals")
  public WalletView wallet(@AuthenticationPrincipal AuthenticatedUser principal) {
    var wallet = wallets.wallet(actors.worker(principal).profileId());
    return new WalletView(
        wallets.summary(wallet),
        banks.current(wallet.id(), false).orElse(null),
        deposits.list(wallet.id()),
        withdrawals.forWallet(wallet.id()));
  }

  @GetMapping("/wallet/transactions")
  @Operation(summary = "Ledger history of the own wallet, newest first")
  public PageResponse<WalletService.Transaction> transactions(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    var wallet = wallets.wallet(actors.worker(principal).profileId());
    return wallets.transactions(wallet.id(), blankToNull(type), from, to, page, size);
  }

  @GetMapping("/wallet/transactions/{id}")
  public WalletService.Transaction transaction(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    var wallet = wallets.wallet(actors.worker(principal).profileId());
    return wallets.transaction(wallet.id(), id);
  }

  @GetMapping("/wallet/debts")
  public List<DebtBook.Debt> debts(@AuthenticationPrincipal AuthenticatedUser principal) {
    var wallet = wallets.wallet(actors.worker(principal).profileId());
    return wallets.debts(wallet.id());
  }

  @PostMapping("/wallet/deposits")
  @Operation(
      summary = "Start a VNPay deposit",
      description =
          "Returns the VNPay payment URL. The deposit is credited only after a verified IPN or a"
              + " server-side query; it repays outstanding debt first.")
  public DepositService.Started deposit(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestBody Amount body,
      HttpServletRequest request) {
    return deposits.start(
        actors.worker(principal), body.amount() == null ? 0 : body.amount(), clientIp(request));
  }

  @PutMapping("/wallet/bank-account")
  @Operation(summary = "Register or replace the payout bank account (admin verification needed)")
  public BankAccountService.BankAccount saveBankAccount(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestBody BankAccountService.Form form) {
    var worker = actors.worker(principal);
    return banks.save(worker.profileId(), worker.userId(), form);
  }

  @PostMapping("/wallet/withdrawals")
  @Operation(
      summary = "Request a simulated withdrawal",
      description =
          "Locks the amount immediately. Send an Idempotency-Key header so a retried request is"
              + " not applied twice. No real money is transferred.")
  public WithdrawalService.Withdrawal withdraw(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestBody Amount body) {
    return withdrawals.request(
        actors.worker(principal), body.amount() == null ? 0 : body.amount(), idempotencyKey);
  }

  @PostMapping("/wallet/withdrawals/{id}/cancel")
  public WithdrawalService.Withdrawal cancelWithdrawal(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    return withdrawals.cancel(actors.worker(principal), id);
  }

  @GetMapping("/earnings")
  @Operation(summary = "Income statistics (Vietnam time months) for a date range")
  public WalletService.Earnings earnings(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    var wallet = wallets.wallet(actors.worker(principal).profileId());
    return wallets.earnings(wallet.id(), from, to);
  }

  // --- booking payments (approved workers) -------------------------------------------------------

  @GetMapping("/bookings/{id}/invoice")
  @Operation(summary = "Invoice of an own booking with the worker's share and commission")
  public InvoiceView invoice(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    return payments.workerInvoice(principal, id);
  }

  @PostMapping("/bookings/{id}/payments/cash/confirm")
  @Operation(summary = "Confirm the cash amount received from the customer")
  public InvoiceView confirmCash(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      @RequestBody Amount body) {
    return payments.confirmCash(
        principal, id, Side.WORKER, body.amount() == null ? -1 : body.amount());
  }

  @PostMapping("/bookings/{id}/payments/dispute")
  @Operation(summary = "Dispute the invoice before it is paid")
  public InvoiceView dispute(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      @RequestBody Reason body) {
    return payments.dispute(principal, id, Side.WORKER, body.reason());
  }

  @PostMapping("/bookings/{id}/refunds/{refundId}/confirm")
  @Operation(summary = "Confirm a cash refund was handed back to the customer")
  public InvoiceView confirmRefund(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      @PathVariable long refundId) {
    return payments.confirmCashRefund(principal, id, refundId, Side.WORKER);
  }

  static String clientIp(HttpServletRequest request) {
    String ip = request.getRemoteAddr();
    return ip == null || ip.isBlank() ? "127.0.0.1" : ip;
  }

  static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
