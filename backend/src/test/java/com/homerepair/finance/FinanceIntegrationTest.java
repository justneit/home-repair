package com.homerepair.finance;

import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.homerepair.finance.admin.AdminFinanceService;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payout.SettlementService;
import com.homerepair.finance.vnpay.MockVnpayGateway;
import com.homerepair.finance.vnpay.PaymentGateway;
import com.homerepair.finance.vnpay.VnpayProperties;
import com.homerepair.finance.vnpay.VnpaySigner;
import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * End-to-end financial flows against the MOCK VNPay provider, which signs with the same HMAC-SHA512
 * code as the Sandbox integration.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FinanceIntegrationTest extends AbstractIntegrationTest {
  private static final String REQUESTS = "/api/v1/customer/service-requests";
  private static final String CUSTOMER_BOOKINGS = "/api/v1/customer/bookings";
  private static final String WORKER_BOOKINGS = "/api/v1/worker/bookings";
  private static final String JOBS = "/api/v1/worker/jobs";
  private static final String MANAGE = "/api/v1/worker/profile/manage";
  private static final String WALLET = "/api/v1/worker/wallet";
  private static final String ADMIN = "/api/v1/admin/finance";
  private static final String IPN = "/api/v1/payments/vnpay/ipn";
  private static final String BA_DINH = "00004";

  @Autowired private UserService users;
  @Autowired private com.homerepair.review.ReviewPolicy reviewPolicy;
  @Autowired private PaymentGateway gateway;
  @Autowired private VnpayProperties vnpay;
  @Autowired private SettlementService settlement;
  @Autowired private AdminFinanceService adminFinance;
  @Autowired private Ledger ledger;
  @Autowired private TransactionTemplate transactions;

  private String admin;
  private long plumbing;
  private int day = 2;

  @BeforeEach
  void setUp() {
    ((MockVnpayGateway) gateway).reset();
    users.createUser(
        "Kế toán", "admin@example.com", "0900000010", "ExamplePassword123", Role.ADMIN);
    admin = accessToken(login("admin@example.com", PASSWORD));
    plumbing =
        jdbc.queryForObject(
            "SELECT id FROM service_categories WHERE name = 'Sửa chữa đường nước'", Long.class);
  }

  // --- VNPay -------------------------------------------------------------------------------------

  @Test
  void vnpayPaymentIsConfirmedOnlyBySignedIpnAndSettlesAfterTheHoldPeriod() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);

    var invoice = get(CUSTOMER_BOOKINGS + "/" + booking + "/invoice", customer);
    assertThat(invoice).hasStatusOk();
    assertThat(invoice).bodyJson().extractingPath("$.status").isEqualTo("UNPAID");
    assertThat(invoice).bodyJson().extractingPath("$.totalAmount").isEqualTo(420_000);
    // The customer never sees the commission.
    assertThat(invoice).bodyJson().extractingPath("$.earnings").isNull();
    assertThat(invoice).bodyJson().extractingPath("$.providerMode").isEqualTo("MOCK");
    var workerInvoice = get(WORKER_BOOKINGS + "/" + booking + "/invoice", worker);
    assertThat(workerInvoice)
        .bodyJson()
        .extractingPath("$.earnings.commissionAmount")
        .isEqualTo(30_000);
    assertThat(workerInvoice)
        .bodyJson()
        .extractingPath("$.earnings.workerShare")
        .isEqualTo(390_000);

    var started = post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", customer, null);
    assertThat(started).hasStatusOk();
    String ref = json(started, "$.txnRef");
    assertThat((String) json(started, "$.paymentUrl")).contains("/payments/vnpay-mock");

    // A forged browser return changes nothing: the server asks the provider instead.
    var forged = new LinkedHashMap<String, String>();
    forged.put("vnp_TxnRef", ref);
    forged.put("vnp_Amount", "42000000");
    forged.put("vnp_ResponseCode", "00");
    forged.put("vnp_TransactionStatus", "00");
    forged.put("vnp_SecureHash", "00ff");
    var returned = get(withParams("/api/v1/payments/vnpay/return", forged), customer);
    assertThat(returned).hasStatusOk();
    assertThat(returned).bodyJson().extractingPath("$.signatureValid").isEqualTo(false);
    assertThat(returned).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
    assertThat(invoiceStatus(booking)).isEqualTo("PENDING_ONLINE");

    // Invalid signature, then a correctly signed but wrong amount.
    var params =
        ((MockVnpayGateway) gateway).complete(ref, 420_000, "x", MockVnpayGateway.Outcome.SUCCESS);
    var tampered = new LinkedHashMap<>(params);
    tampered.put("vnp_Amount", "100");
    assertThat(ipn(tampered)).isEqualTo("97");
    var wrongAmount = new LinkedHashMap<>(params);
    wrongAmount.remove("vnp_SecureHash");
    wrongAmount.put("vnp_Amount", "100");
    wrongAmount.put("vnp_SecureHash", VnpaySigner.sign(vnpay.secret(), wrongAmount));
    assertThat(ipn(wrongAmount)).isEqualTo("04");
    var unknown = new LinkedHashMap<>(params);
    unknown.remove("vnp_SecureHash");
    unknown.put("vnp_TxnRef", "NOPE123");
    unknown.put("vnp_SecureHash", VnpaySigner.sign(vnpay.secret(), unknown));
    assertThat(ipn(unknown)).isEqualTo("01");
    assertThat(invoiceStatus(booking)).isEqualTo("PENDING_ONLINE");

    // The genuine IPN pays the invoice once; the duplicate is acknowledged without effect.
    assertThat(ipn(params)).isEqualTo("00");
    assertThat(ipn(params)).isEqualTo("02");

    var paid = get(CUSTOMER_BOOKINGS + "/" + booking + "/invoice", customer);
    assertThat(paid).bodyJson().extractingPath("$.status").isEqualTo("PAID");
    assertThat(paid).bodyJson().extractingPath("$.paymentMethod").isEqualTo("VNPAY");
    assertThat((String) json(paid, "$.receiptNumber")).startsWith("HMV-");
    assertThat(bookingStatus(booking)).isEqualTo("COMPLETED");
    assertThat(
            jdbc.queryForObject(
                "SELECT payment_status FROM bookings WHERE id = ?", String.class, booking))
        .isEqualTo("PAID");

    // Worker share is pending until the settlement period has passed.
    var wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.pending").isEqualTo(390_000);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.available").isEqualTo(0);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.reserved").isEqualTo(0);
    assertThat(settlement.run()).isZero();
    jdbc.update(
        "UPDATE worker_earnings SET settle_after = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 MINUTE)");
    assertThat(settlement.run()).isEqualTo(1);
    assertThat(settlement.run()).isZero();
    wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.pending").isEqualTo(0);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.available").isEqualTo(390_000);

    var history = get(WALLET + "/transactions", worker);
    assertThat(history)
        .bodyJson()
        .extractingPath("$.items[*].type")
        .asList()
        .contains("ONLINE_PAYMENT", "SETTLEMENT");

    // Commission earned by the platform; ledger is consistent.
    var overview = get(ADMIN + "/overview", admin);
    assertThat(overview).bodyJson().extractingPath("$.commissionEarned").isEqualTo(30_000);
    assertIntegrity();
  }

  @Test
  void failedOrCancelledOnlinePaymentResetsTheInvoiceAndALateDuplicateBecomesARefund() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);

    String first =
        json(
            post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", customer, null),
            "$.txnRef");
    var mock = (MockVnpayGateway) gateway;
    assertThat(ipn(mock.complete(first, 420_000, "x", MockVnpayGateway.Outcome.CANCELLED)))
        .isEqualTo("00");
    assertThat(invoiceStatus(booking)).isEqualTo("UNPAID");

    String second =
        json(
            post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", customer, null),
            "$.txnRef");
    assertThat(second).isNotEqualTo(first);
    assertThat(ipn(mock.complete(second, 420_000, "x", MockVnpayGateway.Outcome.SUCCESS)))
        .isEqualTo("00");
    assertThat(invoiceStatus(booking)).isEqualTo("PAID");

    // Paying again is refused.
    assertThat(post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", customer, null))
        .hasStatus(HttpStatus.CONFLICT);
    assertIntegrity();
  }

  @Test
  void signerProducesVerifiableCanonicalSignatures() {
    var params = new LinkedHashMap<String, String>();
    params.put("vnp_TxnRef", "ABC123");
    params.put("vnp_OrderInfo", "Thanh toan don hang 1");
    params.put("vnp_Amount", "1000000");
    String hash = VnpaySigner.sign("secret", params);
    assertThat(hash).hasSize(128);
    // Sorted by key, URL-encoded with '+' for spaces.
    assertThat(VnpaySigner.canonical(params))
        .isEqualTo("vnp_Amount=1000000&vnp_OrderInfo=Thanh+toan+don+hang+1&vnp_TxnRef=ABC123");
    var signed = new LinkedHashMap<>(params);
    signed.put("vnp_SecureHash", hash);
    assertThat(VnpaySigner.verify("secret", signed)).isTrue();
    signed.put("vnp_Amount", "1000001");
    assertThat(VnpaySigner.verify("secret", signed)).isFalse();
  }

  // --- cash, debts and deposits ------------------------------------------------------------------

  @Test
  void cashNeedsBothConfirmationsAndTheCommissionBecomesDebtRepaidByADeposit() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);

    assertThat(post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/cash", customer, null))
        .hasStatusOk();
    var once =
        post(
            CUSTOMER_BOOKINGS + "/" + booking + "/payments/cash/confirm",
            customer,
            "{\"amount\":420000}");
    assertThat(once).bodyJson().extractingPath("$.status").isEqualTo("PENDING_CASH");
    // A mismatching worker amount does not complete the payment.
    var mismatch =
        post(
            WORKER_BOOKINGS + "/" + booking + "/payments/cash/confirm",
            worker,
            "{\"amount\":400000}");
    assertThat(mismatch).hasStatusOk();
    assertThat(invoiceStatus(booking)).isEqualTo("PENDING_CASH");
    assertThat(jdbc.queryForObject("SELECT status FROM cash_payments", String.class))
        .isEqualTo("MISMATCH");

    // The administrator confirms the full payment after checking with both parties.
    long invoiceId = invoiceId(booking);
    var resolved =
        post(
            ADMIN + "/payments/" + invoiceId + "/cash-resolution",
            admin,
            "{\"paid\":true,\"reason\":\"Đã gọi xác nhận với cả hai bên: khách trả đủ 420.000 ₫.\"}");
    assertThat(resolved).hasStatusOk();
    assertThat(invoiceStatus(booking)).isEqualTo("PAID");
    assertThat(bookingStatus(booking)).isEqualTo("COMPLETED");

    // No deposit and no balance: the whole commission becomes debt due in 7 days.
    var wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.debt").isEqualTo(30_000);
    var debts = get(WALLET + "/debts", worker);
    assertThat(debts).bodyJson().extractingPath("$[0].outstandingAmount").isEqualTo(30_000);

    // Deposit below the minimum is refused; a valid one repays the debt first.
    assertThat(post(WALLET + "/deposits", worker, "{\"amount\":10000}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    var deposit = post(WALLET + "/deposits", worker, "{\"amount\":50000}");
    assertThat(deposit).hasStatusOk();
    String ref = json(deposit, "$.txnRef");
    assertThat(
            ipn(
                ((MockVnpayGateway) gateway)
                    .complete(ref, 50_000, "x", MockVnpayGateway.Outcome.SUCCESS)))
        .isEqualTo("00");
    wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.debt").isEqualTo(0);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.deposit").isEqualTo(20_000);
    assertThat(wallet).bodyJson().extractingPath("$.deposits[0].appliedToDebt").isEqualTo(30_000);

    // The next cash commission is taken from the deposit first, the rest becomes debt.
    int next = awaitingPayment(customer, worker, 300_000);
    post(CUSTOMER_BOOKINGS + "/" + next + "/payments/cash", customer, null);
    post(
        CUSTOMER_BOOKINGS + "/" + next + "/payments/cash/confirm", customer, "{\"amount\":420000}");
    assertThat(
            post(
                WORKER_BOOKINGS + "/" + next + "/payments/cash/confirm",
                worker,
                "{\"amount\":420000}"))
        .hasStatusOk();
    assertThat(invoiceStatus(next)).isEqualTo("PAID");
    wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.deposit").isEqualTo(0);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.debt").isEqualTo(10_000);
    assertIntegrity();
  }

  @Autowired private com.homerepair.finance.payment.CustomerPaymentPolicy paymentPolicy;

  @Test
  void overdueInvoiceBlocksBookingUntilSettled() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    long request = publish(customer);
    int quote =
        json(
            post(
                JOBS + "/" + request + "/quotations",
                worker,
                quotation(300_000, future(20), "09:00")),
            "$.id");
    String url = REQUESTS + "/" + request + "/quotations/" + quote + "/accept";
    jdbc.update(
        "UPDATE booking_invoices SET issued_at=UTC_TIMESTAMP()-INTERVAL 25 HOUR WHERE booking_id=?",
        booking);
    paymentPolicy.remind();
    paymentPolicy.remind();
    jdbc.update(
        "UPDATE booking_invoices SET issued_at=UTC_TIMESTAMP()-INTERVAL 73 HOUR WHERE booking_id=?",
        booking);
    paymentPolicy.remind();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM in_app_notifications WHERE event_key LIKE 'invoice:%:late:%'",
                Integer.class))
        .isEqualTo(2);
    assertThat(post(url, customer, "{\"revision\":1}"))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("CUSTOMER_PAYMENT_OVERDUE");
    payCash(customer, worker, booking);
    assertThat(post(url, customer, "{\"revision\":1}")).hasStatusOk();
  }

  @Test
  void overdueDebtBlocksNewQuotationsAndAcceptance() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    payCash(customer, worker, booking);

    // A quotation submitted before the debt became overdue.
    long request = publish(customer);
    var quoted =
        post(JOBS + "/" + request + "/quotations", worker, quotation(300_000, future(20), "09:00"));
    assertThat(quoted).hasStatus(HttpStatus.CREATED);
    int quotation = json(quoted, "$.id");

    jdbc.update("UPDATE worker_debts SET due_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 DAY)");
    var wallet = get(WALLET, worker);
    assertThat(wallet)
        .bodyJson()
        .extractingPath("$.summary.standing.restrictions")
        .asList()
        .contains("DEBT_OVERDUE");

    long other = publish(customer, "Vòi nước tầng hai bị rò rỉ");
    var refused =
        post(JOBS + "/" + other + "/quotations", worker, quotation(300_000, future(21), "09:00"));
    assertThat(refused).hasStatus(HttpStatus.CONFLICT);
    assertThat(refused)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("WORKER_FINANCIALLY_RESTRICTED");

    var shown = get(REQUESTS + "/" + request + "/quotations", customer);
    assertThat(shown)
        .bodyJson()
        .extractingPath("$[0].unavailableReason")
        .isEqualTo("FINANCIAL_RESTRICTION");
    assertThat(shown).bodyJson().extractingPath("$[0].acceptable").isEqualTo(false);
    var accepted =
        post(
            REQUESTS + "/" + request + "/quotations/" + quotation + "/accept",
            customer,
            "{\"revision\":1}");
    assertThat(accepted).hasStatus(HttpStatus.CONFLICT);
    assertThat(accepted)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("WORKER_FINANCIALLY_RESTRICTED");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM bookings WHERE service_request_id = ?", Long.class, request))
        .isZero();
  }

  // --- withdrawals -------------------------------------------------------------------------------

  @Test
  void withdrawalsNeedAVerifiedAccountLockFundsOnceAndFollowTheAdminFlow() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    payOnlineAndSettle(customer, worker, awaitingPayment(customer, worker, 300_000));

    assertThat(withdraw(worker, 100_000, "withdraw-k1"))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BANK_ACCOUNT_NOT_VERIFIED");
    var account =
        put(
            WALLET + "/bank-account",
            worker,
            "{\"bankName\":\"Vietcombank\",\"accountNumber\":\"0123456789\",\"accountHolder\":\"Nguyen Van Tho\"}");
    assertThat(account).hasStatusOk();
    assertThat(account).bodyJson().extractingPath("$.accountNumberMasked").isEqualTo("•••• 6789");
    assertThat(account).bodyJson().extractingPath("$.accountNumber").isNull();
    int accountId = json(account, "$.id");
    assertThat(post(ADMIN + "/bank-accounts/" + accountId + "/review", admin, "{\"approve\":true}"))
        .hasStatusOk();

    assertThat(withdraw(worker, 10_000, "withdraw-small")).hasStatus(HttpStatus.BAD_REQUEST);
    var first = withdraw(worker, 100_000, "withdraw-k1");
    assertThat(first).hasStatusOk();
    // A retried request with the same key is not applied twice.
    var retried = withdraw(worker, 100_000, "withdraw-k1");
    assertThat((Integer) json(retried, "$.id")).isEqualTo(json(first, "$.id"));
    var wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.available").isEqualTo(290_000);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.locked").isEqualTo(100_000);

    // Rejection releases the locked funds.
    int id = json(first, "$.id");
    assertThat(post(ADMIN + "/withdrawals/" + id + "/decision", admin, "{\"decision\":\"REJECT\"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            post(
                ADMIN + "/withdrawals/" + id + "/decision",
                admin,
                "{\"decision\":\"REJECT\",\"note\":\"Sai thông tin chủ tài khoản\"}"))
        .hasStatusOk();
    wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.available").isEqualTo(390_000);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.locked").isEqualTo(0);

    // Concurrent requests for the whole balance: exactly one succeeds.
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      var barrier = new CyclicBarrier(2);
      List<Future<Integer>> results = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        String key = "race-key-" + i;
        results.add(
            pool.submit(() -> {
              barrier.await();
              return withdraw(worker, 390_000, key).getResponse().getStatus();
            }));
      }
      List<Integer> statuses = new ArrayList<>();
      for (var r : results) statuses.add(r.get());
      assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    } finally {
      pool.shutdownNow();
    }
    int paid =
        jdbc.queryForObject(
            "SELECT id FROM withdrawal_requests WHERE status = 'REQUESTED'", Integer.class);
    for (String decision : List.of("APPROVE", "PROCESS", "PAID")) {
      assertThat(
              post(
                  ADMIN + "/withdrawals/" + paid + "/decision",
                  admin,
                  "{\"decision\":\"" + decision + "\",\"note\":\"Chuyển khoản mô phỏng\"}"))
          .hasStatusOk();
    }
    wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.available").isEqualTo(0);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.locked").isEqualTo(0);
    assertThat(wallet).bodyJson().extractingPath("$.withdrawals[0].status").isEqualTo("PAID");
    assertIntegrity();
  }

  // --- refunds and disputes ----------------------------------------------------------------------

  @Test
  void refundReversesCommissionProportionally() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    payOnlineAndSettle(customer, worker, booking);
    assertThat(review(booking, customer, 2, 0)).hasStatusOk();
    long invoiceId = invoiceId(booking);

    // More than paid is refused.
    assertThat(
            post(
                ADMIN + "/payments/" + invoiceId + "/refunds",
                admin,
                "{\"commissionableAmount\":400000,\"materialAmount\":120000,\"reason\":\"Hoàn tiền vượt quá số đã thanh toán\"}"))
        .hasStatus4xxClientError();

    var refund =
        post(
            ADMIN + "/payments/" + invoiceId + "/refunds",
            admin,
            "{\"commissionableAmount\":100000,\"materialAmount\":0,\"reason\":\"Khách hàng phàn nàn một phần công việc chưa đạt.\"}");
    assertThat(refund).hasStatusOk();
    assertThat(get("/api/v1/worker/reviews", worker))
        .bodyJson()
        .extractingPath("$.summary.score.average")
        .isEqualTo(2.0);
    // 100,000 of 300,000 commissionable → one third of the 30,000 commission.
    assertThat(refund).bodyJson().extractingPath("$.commissionReversed").isEqualTo(10_000);
    var detail = get(ADMIN + "/payments/" + invoiceId, admin);
    assertThat(detail).bodyJson().extractingPath("$.invoice.refundedAmount").isEqualTo(100_000);
    // Worker bears 90,000 of the refund (from the settled balance).
    var wallet = get(WALLET, worker);
    assertThat(wallet).bodyJson().extractingPath("$.summary.balances.available").isEqualTo(300_000);
    assertIntegrity();
  }

  @Test
  void postPaymentDisputeHoldsOnlyThatEarningUntilResolved() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    payOnline(customer, booking);

    var disputed =
        post(
            CUSTOMER_BOOKINGS + "/" + booking + "/payments/dispute",
            customer,
            "{\"reason\":\"Vòi nước lại rò rỉ sau một ngày sử dụng.\"}");
    assertThat(disputed).hasStatusOk();
    assertThat(disputed).bodyJson().extractingPath("$.dispute.status").isEqualTo("OPEN");
    assertThat(jdbc.queryForObject("SELECT status FROM worker_earnings", String.class))
        .isEqualTo("HELD");

    jdbc.update(
        "UPDATE worker_earnings SET settle_after = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 MINUTE)");
    assertThat(settlement.run()).isZero();

    // The chat of the booking is kept for the dispute.
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_disputes WHERE status = 'OPEN' AND booking_id = ?",
                Long.class,
                booking))
        .isOne();

    int disputeId = json(disputed, "$.dispute.id");
    assertThat(
            post(
                ADMIN + "/disputes/" + disputeId + "/resolution",
                admin,
                "{\"outcome\":\"RELEASED\",\"note\":\"Thợ đã quay lại khắc phục miễn phí.\"}"))
        .hasStatusOk();
    assertThat(settlement.run()).isEqualTo(1);
    assertThat(get(WALLET, worker))
        .bodyJson()
        .extractingPath("$.summary.balances.available")
        .isEqualTo(390_000);
    assertIntegrity();
  }

  // --- authorization and safeguards --------------------------------------------------------------

  @Test
  void financeEndpointsEnforceOwnershipAndRoles() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    String stranger = customer("other@example.com", "0902345679");
    String otherWorker = approvedWorker("khac@example.com", "0912345679");

    assertThat(get(CUSTOMER_BOOKINGS + "/" + booking + "/invoice", stranger))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", stranger, null))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(WORKER_BOOKINGS + "/" + booking + "/invoice", otherWorker))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(WALLET, customer)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get(ADMIN + "/overview", worker)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get(ADMIN + "/overview", null)).hasStatus(HttpStatus.UNAUTHORIZED);

    // Another customer cannot complete or inspect someone else's checkout.
    String ref =
        json(
            post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", customer, null),
            "$.txnRef");
    assertThat(
            post(
                "/api/v1/payments/vnpay/mock/" + ref + "/complete",
                stranger,
                "{\"outcome\":\"SUCCESS\"}"))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get("/api/v1/payments/vnpay/transactions/" + ref, stranger))
        .hasStatus(HttpStatus.NOT_FOUND);
    var completed =
        post(
            "/api/v1/payments/vnpay/mock/" + ref + "/complete",
            customer,
            "{\"outcome\":\"SUCCESS\"}");
    assertThat(completed).hasStatusOk();
    assertThat(invoiceStatus(booking)).isEqualTo("PAID");

    // Adjustments need a reason and never make a balance negative.
    long walletId =
        jdbc.queryForObject(
            "SELECT wallet_id FROM booking_invoices WHERE booking_id = ?", Long.class, booking);
    assertThat(
            post(
                ADMIN + "/wallets/" + walletId + "/adjustments",
                admin,
                "{\"bucket\":\"AVAILABLE\",\"direction\":\"DECREASE\",\"amount\":1000,\"reason\":\"\"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            post(
                ADMIN + "/wallets/" + walletId + "/adjustments",
                admin,
                "{\"bucket\":\"AVAILABLE\",\"direction\":\"DECREASE\",\"amount\":1000,\"reason\":\"Điều chỉnh thử nghiệm sai số\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(
            post(
                ADMIN + "/wallets/" + walletId + "/adjustments",
                admin,
                "{\"bucket\":\"AVAILABLE\",\"direction\":\"INCREASE\",\"amount\":5000,\"reason\":\"Bồi thường phí chuyển khoản cho thợ\"}"))
        .hasStatusOk();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM finance_audit_logs WHERE action = 'WALLET_ADJUSTED'",
                Long.class))
        .isOne();
    assertIntegrity();
  }

  @Test
  void unbalancedLedgerEntriesAreRejectedAndRolledBack() {
    String worker = approvedWorker("tho@example.com", "0912345678");
    long walletId = jdbc.queryForObject("SELECT id FROM worker_wallets", Long.class);
    assertThat(worker).isNotBlank();
    long before = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_transactions", Long.class);
    assertThatThrownBy(() ->
            transactions.executeWithoutResult(status ->
                ledger.post(
                    new Ledger.Entry("ADMIN_ADJUSTMENT", "unbalanced-" + UUID.randomUUID(), "test")
                        .wallet(walletId)
                        .post(LedgerAccount.WORKER_AVAILABLE, 1_000)
                        .post(LedgerAccount.PLATFORM_ADJUSTMENTS, 999))))
        .isInstanceOf(IllegalStateException.class);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_transactions", Long.class))
        .isEqualTo(before);
    assertThat(jdbc.queryForObject("SELECT available_balance FROM worker_wallets", Long.class))
        .isZero();
  }

  // --- helpers -----------------------------------------------------------------------------------

  private MvcTestResult review(int booking, String token, int rating, int revision) {
    var request =
        multipart(
                revision == 0 ? HttpMethod.POST : HttpMethod.PUT,
                CUSTOMER_BOOKINGS + "/" + booking + "/review")
            .file(
                new MockMultipartFile(
                    "draft",
                    "",
                    "application/json",
                    ("""
                      {"rating":%d,"feedback":"Làm cẩn thận","revision":%d,"tags":["WORKMANSHIP"]}
                    """)
                        .formatted(rating, revision)
                        .getBytes(StandardCharsets.UTF_8)))
            .file(renamed(png("sample"), "photos"));
    request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return mvc.perform(request);
  }

  @Test
  void reviewLifecycle() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    assertThat(review(booking, customer, 4, 0)).hasStatus(HttpStatus.CONFLICT);
    payOnline(customer, booking);
    assertThat(review(booking, worker, 4, 0)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(review(booking, customer("other@example.com", "0981234567"), 4, 0))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(review(booking, customer, 6, 0)).hasStatus4xxClientError();
    var barrier = new CyclicBarrier(2);
    try (var pool = Executors.newFixedThreadPool(2)) {
      List<Future<Integer>> calls = new ArrayList<>();
      for (int i = 0; i < 2; i++)
        calls.add(
            pool.submit(() -> {
              barrier.await();
              return review(booking, customer, 2, 0).getResponse().getStatus();
            }));
      assertThat(List.of(calls.getFirst().get(), calls.getLast().get()))
          .containsExactlyInAnyOrder(200, 409);
    }
    assertThat(review(booking, customer, 4, 1)).hasStatusOk();
    var mine = get(CUSTOMER_BOOKINGS + "/" + booking + "/review", customer);
    assertThat(mine).hasStatusOk();
    int id = json(mine, "$.review.id");
    int profile = json(mine, "$.review.workerId");
    int photo = json(mine, "$.review.photos[0]");
    var url = "/api/v1/workers/" + profile + "/reviews";
    assertThat(get("/api/v1/workers", null))
        .bodyJson()
        .extractingPath("$[0].score.count")
        .isEqualTo(1);
    assertThat(get(url + "/photos/" + photo, null)).hasStatusOk();
    var list = get(url + "?rating=4", null);
    assertThat(list).hasStatusOk();
    assertThat(list).bodyJson().extractingPath("$.summary.score.average").isEqualTo(4.0);
    assertThat(list).bodyJson().extractingPath("$.summary.distribution.4").isEqualTo(1);
    assertThat(list).bodyJson().extractingPath("$.summary.completed").isEqualTo(1);
    assertThat(list)
        .bodyJson()
        .extractingPath("$.summary.positiveTags[0]")
        .isEqualTo("WORKMANSHIP");
    assertThat(list.getResponse().getContentAsString())
        .doesNotContain("owner@example.com", "0902345678", "customerId", "address", "payableAmount")
        .contains("***");
    var response = "/api/v1/worker/reviews/" + id + "/response";
    String reply = "{\"revision\":2,\"text\":\"Cảm ơn bạn\"}";
    assertThat(post(response, customer, reply)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(post(response, worker, reply)).hasStatusOk();
    assertThat(post(response, worker, reply)).hasStatus(HttpStatus.CONFLICT);
    assertThat(put(response, worker, reply.replace("2", "3"))).hasStatusOk();
    var adminPath = "/api/v1/admin/reviews/" + id + "/moderation";
    String hide =
        "{\"revision\":4,\"target\":\"RESPONSE\",\"decision\":\"HIDE\",\"reason\":\"Thông tin cá nhân\"}";
    assertThat(
            post(
                "/api/v1/customer/reviews/" + id + "/reports",
                customer,
                hide.replace("\"decision\":\"HIDE\",", "")))
        .hasStatusOk();
    assertThat(get("/api/v1/admin/reviews?status=REPORTED", admin))
        .bodyJson()
        .extractingPath("$.items[0].id")
        .isEqualTo(id);
    assertThat(post(adminPath, worker, hide)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(post(adminPath, admin, hide.replace("Thông tin cá nhân", " ")))
        .hasStatus4xxClientError();
    assertThat(post(adminPath, admin, hide)).hasStatusOk();
    assertThat(get(url, null).getResponse().getContentAsString()).doesNotContain("Cảm ơn bạn");
    assertThat(get(url, null)).bodyJson().extractingPath("$.summary.score.count").isEqualTo(1);
    String hideReview = hide.replace("RESPONSE", "REVIEW");
    assertThat(post(adminPath, admin, hideReview.replace("4", "5"))).hasStatusOk();
    assertThat(get(url, null)).bodyJson().extractingPath("$.summary.score.count").isEqualTo(0);
    assertThat(get(url + "/photos/" + photo, null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(adminPath, admin, hideReview.replace("4", "6").replace("HIDE", "RESTORE")))
        .hasStatusOk();
    assertThat(get(url, null)).bodyJson().extractingPath("$.summary.score.count").isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM in_app_notifications WHERE event_key LIKE 'review:%' OR event_key LIKE 'response:%'",
                Integer.class))
        .isEqualTo(2);
    jdbc.update("UPDATE booking_reviews SET created_at=UTC_TIMESTAMP()-INTERVAL 8 DAY");
    assertThat(review(booking, customer, 3, 7)).hasStatus(HttpStatus.CONFLICT);
    assertThat(post(adminPath, admin, hide.replace("4", "7").replace("HIDE", "RESTORE")))
        .hasStatusOk();
    assertThat(
            mvc.delete()
                .uri(response + "?revision=8")
                .header(HttpHeaders.AUTHORIZATION, bearer(worker))
                .exchange())
        .hasStatusOk();
    assertThat(get("/api/v1/customer/reviews", customer).getResponse().getContentAsString())
        .doesNotContain("Cảm ơn bạn");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM review_events WHERE action='EDIT'", Integer.class))
        .isOne();
  }

  @Test
  void reviewWindowAndDispute() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = awaitingPayment(customer, worker, 300_000);
    payOnline(customer, booking);
    jdbc.update(
        "UPDATE booking_events SET created_at=UTC_TIMESTAMP()-INTERVAL 31 DAY WHERE action='PAYMENT_COMPLETED'");
    assertThat(review(booking, customer, 4, 0)).hasStatus(HttpStatus.CONFLICT);
    jdbc.update(
        "UPDATE booking_events SET created_at=UTC_TIMESTAMP()-INTERVAL 2 DAY WHERE action='PAYMENT_COMPLETED'");
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + booking + "/payments/dispute",
                customer,
                "{\"reason\":\"Vòi nước lại rò rỉ sau một ngày sử dụng.\"}"))
        .hasStatusOk();
    assertThat(review(booking, customer, 4, 0)).hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void reviewAfterWaiverAndReminder() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = startedBooking(customer, worker, 300_000);
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + booking + "/dispute",
                customer,
                "{\"reason\":\"Không thống nhất phương án sửa chữa.\"}"))
        .hasStatusOk();
    assertThat(review(booking, customer, 3, 0)).hasStatus(HttpStatus.CONFLICT);
    assertThat(
            post(
                ADMIN + "/disputed-bookings/" + booking + "/resolution",
                admin,
                "{\"laborCost\":0,\"materialCost\":0,\"inspectionOnly\":false,\"note\":\"Hai bên đồng ý miễn phí sửa chữa.\"}"))
        .hasStatusOk();
    jdbc.update(
        "UPDATE booking_events SET created_at=UTC_TIMESTAMP()-INTERVAL 2 DAY WHERE action='DISPUTE_RESOLVED'");
    reviewPolicy.remind();
    reviewPolicy.remind();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM in_app_notifications WHERE event_key LIKE 'review-reminder:%'",
                Integer.class))
        .isOne();
    assertThat(review(booking, customer, 3, 0)).hasStatusOk();
    assertThat(get("/api/v1/worker/reviews?status=UNANSWERED", worker))
        .bodyJson()
        .extractingPath("$.items[0].rating")
        .isEqualTo(3);
  }

  @Test
  void reviewReputationCountsOnlyWorkerCancellations() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int first = awaitingPayment(customer, worker, 300_000);
    payOnline(customer, first);
    assertThat(review(first, customer, 2, 0)).hasStatusOk();
    int second = awaitingPayment(customer, worker, 300_000);
    payOnline(customer, second);
    assertThat(review(second, customer, 5, 0)).hasStatusOk();
    String reason = "{\"reason\":\"Không thể sắp xếp thời gian thực hiện.\"}";
    int cancelled = confirmedBooking(customer, worker, 300_000);
    assertThat(post(CUSTOMER_BOOKINGS + "/" + cancelled + "/cancel", customer, reason))
        .hasStatusOk();
    assertThat(review(cancelled, customer, 4, 0)).hasStatus(HttpStatus.CONFLICT);
    int declined = confirmedBooking(customer, worker, 300_000);
    assertThat(post(WORKER_BOOKINGS + "/" + declined + "/cancel", worker, reason)).hasStatusOk();
    var result = get("/api/v1/worker/reviews?rating=2&sort=LOWEST", worker);
    assertThat(result).bodyJson().extractingPath("$.summary.completionRate").isEqualTo(66.7);
    assertThat(result).bodyJson().extractingPath("$.summary.completed").isEqualTo(2);
    assertThat(result).bodyJson().extractingPath("$.summary.score.average").isEqualTo(3.5);
    assertThat(result).bodyJson().extractingPath("$.items").asList().hasSize(1);
    int id = json(result, "$.items[0].id");
    String stranger = approvedWorker("stranger@example.com", "0912345671");
    assertThat(
            post(
                "/api/v1/worker/reviews/" + id + "/response",
                stranger,
                "{\"revision\":1,\"text\":\"Xin chào\"}"))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  private void assertIntegrity() {
    var integrity = adminFinance.integrity();
    assertThat(integrity.problems()).isEmpty();
    assertThat(integrity.consistent()).isTrue();
  }

  private String ipn(Map<String, String> params) {
    var result = mvc.get().uri(withParams(IPN, params)).exchange();
    assertThat(result).hasStatusOk();
    return json(result, "$.RspCode");
  }

  private static String withParams(String path, Map<String, String> params) {
    var builder = UriComponentsBuilder.fromPath(path);
    params.forEach(builder::queryParam);
    return builder.encode().build().toUriString();
  }

  private void payOnline(String customer, int booking) {
    String ref =
        json(
            post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/vnpay", customer, null),
            "$.txnRef");
    long amount =
        jdbc.queryForObject(
            "SELECT total_amount FROM booking_invoices WHERE booking_id = ?", Long.class, booking);
    assertThat(
            ipn(
                ((MockVnpayGateway) gateway)
                    .complete(ref, amount, "x", MockVnpayGateway.Outcome.SUCCESS)))
        .isEqualTo("00");
  }

  private void payOnlineAndSettle(String customer, String worker, int booking) {
    payOnline(customer, booking);
    jdbc.update(
        "UPDATE worker_earnings SET settle_after = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 MINUTE)");
    settlement.run();
    assertThat(worker).isNotBlank();
  }

  private void payCash(String customer, String worker, int booking) {
    post(CUSTOMER_BOOKINGS + "/" + booking + "/payments/cash", customer, null);
    post(
        CUSTOMER_BOOKINGS + "/" + booking + "/payments/cash/confirm",
        customer,
        "{\"amount\":420000}");
    post(WORKER_BOOKINGS + "/" + booking + "/payments/cash/confirm", worker, "{\"amount\":420000}");
    assertThat(invoiceStatus(booking)).isEqualTo("PAID");
  }

  private MvcTestResult withdraw(String worker, long amount, String key) {
    return mvc.method(HttpMethod.POST)
        .uri(WALLET + "/withdrawals")
        .header(HttpHeaders.AUTHORIZATION, bearer(worker))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"amount\":" + amount + "}")
        .exchange();
  }

  private String invoiceStatus(int booking) {
    return jdbc.queryForObject(
        "SELECT status FROM booking_invoices WHERE booking_id = ?", String.class, booking);
  }

  private long invoiceId(int booking) {
    return jdbc.queryForObject(
        "SELECT id FROM booking_invoices WHERE booking_id = ?", Long.class, booking);
  }

  private String bookingStatus(int booking) {
    return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, booking);
  }

  /** Publishes a request, quotes, accepts and completes it; returns a booking awaiting payment. */
  private int awaitingPayment(String customer, String worker, long labor) {
    int booking = startedBooking(customer, worker, labor);
    assertThat(submitCompletion(worker, booking)).hasStatusOk();
    assertThat(post(CUSTOMER_BOOKINGS + "/" + booking + "/completion/confirm", customer, null))
        .hasStatusOk();
    assertThat(bookingStatus(booking)).isEqualTo("AWAITING_PAYMENT");
    return booking;
  }

  private int startedBooking(String customer, String worker, long labor) {
    int booking = confirmedBooking(customer, worker, labor);
    jdbc.update(
        "UPDATE bookings SET starts_at=UTC_TIMESTAMP(),ends_at=UTC_TIMESTAMP()+INTERVAL 1 HOUR WHERE id=?",
        booking);
    String url = WORKER_BOOKINGS + "/" + booking;
    assertThat(post(url + "/depart", worker, null)).hasStatusOk();
    assertThat(post(url + "/arrive", worker, null)).hasStatusOk();
    String code =
        jdbc.queryForObject("SELECT arrival_code FROM bookings WHERE id=?", String.class, booking);
    assertThat(post(url + "/arrive", worker, "{\"code\":\"" + code + "\"}")).hasStatusOk();
    assertThat(post(url + "/start", worker, null)).hasStatusOk();
    return booking;
  }

  private int confirmedBooking(String customer, String worker, long labor) {
    long request = publish(customer);
    var quoted =
        post(
            JOBS + "/" + request + "/quotations", worker, quotation(labor, future(day++), "09:00"));
    assertThat(quoted).hasStatus(HttpStatus.CREATED);
    int quotation = json(quoted, "$.id");
    assertThat(
            post(
                REQUESTS + "/" + request + "/quotations/" + quotation + "/accept",
                customer,
                "{\"revision\":1}"))
        .hasStatusOk();
    int booking =
        jdbc.queryForObject(
            "SELECT id FROM bookings WHERE service_request_id = ?", Integer.class, request);
    return booking;
  }

  private MvcTestResult submitCompletion(String worker, int booking) {
    String data =
        """
        {"workSummary":"Đã thay ron và siết lại đầu nối, chạy thử 15 phút không còn rò rỉ.",
         "notes":"Nên kiểm tra lại sau 1 tuần.","warrantyInfo":"Bảo hành 3 tháng."}
        """;
    var request =
        multipart(HttpMethod.POST, WORKER_BOOKINGS + "/" + booking + "/completion")
            .file(
                new MockMultipartFile(
                    "data",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    data.getBytes(StandardCharsets.UTF_8)))
            .file(renamed(png("before"), "beforePhotos"))
            .file(renamed(jpeg("after"), "afterPhotos"));
    request.header(HttpHeaders.AUTHORIZATION, bearer(worker));
    return mvc.perform(request);
  }

  private static MockMultipartFile renamed(MockMultipartFile file, String part) {
    try {
      return new MockMultipartFile(
          part, file.getOriginalFilename(), file.getContentType(), file.getBytes());
    } catch (java.io.IOException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private String customer(String email, String phone) {
    assertThat(register(email, phone, "CUSTOMER")).hasStatus(HttpStatus.CREATED);
    return accessToken(login(email, PASSWORD));
  }

  private long publish(String token) {
    return publish(token, "Vòi nước bị rò rỉ");
  }

  private long publish(String token, String title) {
    var address =
        post(
            "/api/v1/customer/addresses",
            token,
            """
            {"label":"HOME","contactName":"Nguyen Van A","contactPhone":"0902345678",
             "provinceCode":"01","wardCode":"%s","streetAddress":"10 Pho Hue","notes":"Cong ben",
             "latitude":21.031,"longitude":105.849}
            """
                .formatted(BA_DINH));
    if (address.getResponse().getStatus() != 201) {
      address = get("/api/v1/customer/addresses", token);
    }
    int addressId =
        address.getResponse().getStatus() == 201 ? json(address, "$.id") : json(address, "$[0].id");
    String data =
        """
        {"clientRequestId":"%s","categoryId":%d,"title":"%s",
         "description":"Vòi nước bồn rửa chén bị rỉ nước liên tục cả ngày",
         "addressId":%d,"scheduleType":"FLEXIBLE","estimatedBudget":500000}
        """
            .formatted(UUID.randomUUID(), plumbing, title, addressId);
    var request =
        multipart(HttpMethod.POST, REQUESTS)
            .file(
                new MockMultipartFile(
                    "data",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    data.getBytes(StandardCharsets.UTF_8)));
    request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    var result = mvc.perform(request);
    assertThat(result).hasStatus(HttpStatus.CREATED);
    return ((Number) json(result, "$.id")).longValue();
  }

  private String approvedWorker(String email, String phone) {
    var registration =
        post("/api/v1/auth/register/worker")
            .multipart()
            .file(jsonPart("data", withEmailVerification(registrationJson(email, phone, plumbing))))
            .file(png("profilePhoto"))
            .file(png("idCardFront"))
            .file(png("idCardBack"))
            .file(jpeg("portrait"))
            .exchange();
    assertThat(registration).hasStatus(HttpStatus.CREATED);
    String token = accessToken(login(email, PASSWORD));
    long application =
        jdbc.queryForObject(
            """
            SELECT p.current_application_id FROM worker_profiles p JOIN users u ON u.id = p.user_id
            WHERE u.email = ?
            """,
            Long.class,
            email);
    assertThat(
            post("/api/v1/admin/worker-verifications/" + application + "/approve")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .exchange())
        .hasStatusOk();
    assertThat(
            put(
                MANAGE + "/service-areas",
                token,
                "{\"areas\":[{\"provinceCode\":\"01\",\"wardCode\":\"%s\"}]}".formatted(BA_DINH)))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(put(MANAGE + "/availability", token, "{\"availability\":\"AVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    return token;
  }

  private static String quotation(long labor, String date, String time) {
    return """
    {"laborCost":%d,"materialCost":120000,"inspectionFee":50000,
     "approach":"Thay ron cao su và siết lại đầu nối, kiểm tra rò rỉ sau khi lắp.",
     "appointmentDate":"%s","appointmentTime":"%s","estimatedDurationMinutes":90,
     "notes":"Mang sẵn vật tư thay thế."}
    """
        .formatted(labor, date, time);
  }

  private static String future(int days) {
    return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(days).toString();
  }

  private MvcTestResult get(String uri, String token) {
    var request = mvc.get().uri(uri);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return request.exchange();
  }

  private MvcTestResult put(String uri, String token, String json) {
    var request = mvc.put().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(token));
    if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
    return request.exchange();
  }

  private MvcTestResult post(String uri, String token, String json) {
    var request = mvc.method(HttpMethod.POST).uri(uri);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
    return request.exchange();
  }
}
