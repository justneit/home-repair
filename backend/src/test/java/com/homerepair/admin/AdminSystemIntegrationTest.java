package com.homerepair.admin;

import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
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

/**
 * Phase 12: centralized administration (accounts, bookings, disputes, reports, settings, audit).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminSystemIntegrationTest extends AbstractIntegrationTest {
  private static final String REQUESTS = "/api/v1/customer/service-requests";
  private static final String WORKER_BOOKINGS = "/api/v1/worker/bookings";
  private static final String JOBS = "/api/v1/worker/jobs";
  private static final String MANAGE = "/api/v1/worker/profile/manage";
  private static final String BA_DINH = "00004";

  @Autowired private UserService users;

  private String admin;
  private long plumbing;
  private int day = 2;

  @BeforeEach
  void setUp() {
    users.createUser(
        "Quản trị", "admin@example.com", "0900000010", "ExamplePassword123", Role.ADMIN);
    admin = accessToken(login("admin@example.com", PASSWORD));
    plumbing =
        jdbc.queryForObject(
            "SELECT id FROM service_categories WHERE name = 'Sửa chữa đường nước'", Long.class);
  }

  // --- authorization
  // -------------------------------------------------------------------------------

  @Test
  void managementEndpointsRequireAnActiveAdministrator() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    List<String> endpoints =
        List.of(
            "/api/v1/admin/dashboard",
            "/api/v1/admin/reports/finance",
            "/api/v1/admin/reports/services/export",
            "/api/v1/admin/users",
            "/api/v1/admin/bookings",
            "/api/v1/admin/service-requests",
            "/api/v1/admin/disputes",
            "/api/v1/admin/settings",
            "/api/v1/admin/audit-logs");
    for (String uri : endpoints) {
      assertThat(get(uri, null)).as(uri).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(get(uri, customer)).as(uri).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(get(uri, worker)).as(uri).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(get(uri, admin)).as(uri).hasStatusOk();
    }
    // Audit logs are read-only: no write method is mapped.
    assertThat(
            mvc.delete()
                .uri("/api/v1/admin/audit-logs/1")
                .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                .exchange()
                .getResponse()
                .getStatus())
        .isIn(404, 405);
    assertThat(get("/api/v1/admin/reports/unknown", admin)).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(get("/api/v1/admin/reports/users?from=2026-12-10&to=2026-12-01", admin))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(get("/api/v1/admin/reports/services?status=BOGUS", admin))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  // --- accounts
  // ------------------------------------------------------------------------------------

  @Test
  void suspensionEndsSessionsBlocksActivityAndIsAuditedUntilRestored() {
    String customer = customer("owner@example.com", "0902345678");
    long id = userId("owner@example.com");
    String users = "/api/v1/admin/users/" + id;

    assertThat(post(users + "/suspend", admin, "{\"reason\":\"ngắn\"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            post(
                users + "/suspend",
                admin,
                "{\"reason\":\"Vi phạm điều khoản sử dụng nhiều lần.\"}"))
        .hasStatusOk();
    assertThat(
            post(
                users + "/suspend",
                admin,
                "{\"reason\":\"Vi phạm điều khoản sử dụng nhiều lần.\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    // The issued access token is no longer accepted and a new sign-in is refused.
    assertThat(get("/api/v1/customer/addresses", customer).getResponse().getStatus())
        .isIn(401, 403);
    assertThat(login("owner@example.com", PASSWORD).getResponse().getStatus()).isNotEqualTo(200);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class,
                id))
        .isZero();
    assertThat(get("/api/v1/admin/audit-logs?category=ACCOUNT", admin))
        .bodyJson()
        .extractingPath("$.items[0].action")
        .isEqualTo("ACCOUNT_SUSPENDED");
    // History is kept and nothing is deleted.
    assertThat(get(users, admin))
        .bodyJson()
        .extractingPath("$.account.status")
        .isEqualTo("SUSPENDED");

    assertThat(post(users + "/restore", admin, "{\"reason\":\"Đã xác minh lại và khôi phục.\"}"))
        .hasStatusOk();
    assertThat(login("owner@example.com", PASSWORD)).hasStatusOk();
    // Administrators cannot be suspended through this endpoint.
    long adminId = userId("admin@example.com");
    assertThat(
            post(
                "/api/v1/admin/users/" + adminId + "/suspend",
                admin,
                "{\"reason\":\"Không được phép khóa quản trị.\"}"))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get("/api/v1/admin/users?role=CUSTOMER&q=owner", admin))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(1);
  }

  // --- bookings
  // ------------------------------------------------------------------------------------

  @Test
  void adminCancellationNeedsAReasonUsesTheBookingWorkflowAndIsAudited() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = confirmedBooking(customer, worker, 300_000);
    String cancel = "/api/v1/admin/bookings/" + booking + "/cancel";

    assertThat(get("/api/v1/admin/bookings/" + booking, admin))
        .bodyJson()
        .extractingPath("$.cancellable")
        .isEqualTo(true);
    assertThat(post(cancel, admin, "{\"reason\":\"\"}")).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(post(cancel, admin, "{\"reason\":\"Thợ bị tạm khóa tài khoản, hủy lịch.\"}"))
        .hasStatusOk();
    assertThat(
            jdbc.queryForMap(
                "SELECT status, closure_reason, closed_by_role FROM bookings WHERE id = ?",
                booking))
        .containsEntry("status", "CANCELLED")
        .containsEntry("closure_reason", "ADMIN_CANCELLED")
        .containsEntry("closed_by_role", "ADMIN");
    assertThat(post(cancel, admin, "{\"reason\":\"Thợ bị tạm khóa tài khoản, hủy lịch.\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'BOOKING_CANCELLED_BY_ADMIN'",
                Integer.class))
        .isOne();

    // Report figures come from the same rows: one confirmed booking, cancelled by an admin.
    var report = get("/api/v1/admin/reports/services", admin);
    assertThat(report).hasStatusOk();
    assertThat(metric(report, "bookings")).isEqualTo(1);
    assertThat(metric(report, "cancellationRate")).isEqualTo(100.0);
    assertThat(metric(report, "completionRate")).isEqualTo(0.0);
    var export = get("/api/v1/admin/reports/services/export", admin);
    assertThat(export).hasStatusOk();
    byte[] body = export.getResponse().getContentAsByteArray();
    assertThat(new String(body, StandardCharsets.UTF_8)).startsWith("\uFEFF");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'REPORT_EXPORTED'",
                Integer.class))
        .isOne();
  }

  @Test
  void emptyPeriodsReportNoRatesInsteadOfZero() {
    var report = get("/api/v1/admin/reports/services?from=2026-01-01&to=2026-01-31", admin);
    assertThat(report).hasStatusOk();
    assertThat(metric(report, "requests")).isEqualTo(0);
    assertThat(metric(report, "completionRate")).isNull();
    assertThat(get("/api/v1/admin/reports/finance?granularity=MONTH", admin)).hasStatusOk();
    assertThat(get("/api/v1/admin/reports/quality", admin)).hasStatusOk();
    assertThat(get("/api/v1/admin/reports/workers", admin)).hasStatusOk();
    assertThat(get("/api/v1/admin/reports/users?granularity=YEAR", admin)).hasStatusOk();
    assertThat(get("/api/v1/admin/dashboard", admin))
        .bodyJson()
        .extractingPath("$.tasks[*].key")
        .asList()
        .contains("overdueConfirmation");
  }

  // --- disputes
  // ------------------------------------------------------------------------------------

  @Test
  void disputeCaseLifecycleWithEvidenceRequestAndResolution() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = startedBooking(customer, worker, 300_000);

    assertThat(get("/api/v1/customer/disputes/eligibility?bookingId=" + booking, customer))
        .bodyJson()
        .extractingPath("$.canSuspendService")
        .isEqualTo(true);
    var opened = openCase(customer, booking, "POOR_QUALITY", true);
    assertThat(opened).hasStatusOk();
    int id = json(opened, "$.summary.id");
    assertThat(bookingStatus(booking)).isEqualTo("DISPUTED");
    // No duplicate active case for the same issue.
    assertThat(openCase(customer, booking, "POOR_QUALITY", false)).hasStatus(HttpStatus.CONFLICT);
    // A worker-only category is refused to the customer.
    assertThat(openCase(customer, booking, "PAYMENT_REFUSAL", false))
        .hasStatus(HttpStatus.BAD_REQUEST);

    String workerCase = "/api/v1/worker/disputes/" + id;
    assertThat(get(workerCase, worker)).hasStatusOk();
    assertThat(statement(worker, id, "Tôi đã làm đúng phạm vi báo giá.", "worker")).hasStatusOk();
    // Each side sees its own statements; the worker's statement is not shown to the customer.
    var customerView = get("/api/v1/customer/disputes/" + id, customer);
    assertThat(customerView)
        .bodyJson()
        .extractingPath("$.entries[?(@.kind=='STATEMENT')]")
        .asArray()
        .isEmpty();
    // An outsider cannot read the case.
    String outsider = customer("other@example.com", "0903456789");
    assertThat(get("/api/v1/customer/disputes/" + id, outsider)).hasStatus(HttpStatus.NOT_FOUND);

    String adminCase = "/api/v1/admin/disputes/" + id;
    int revision = json(get(adminCase, admin), "$.revision");
    assertThat(post(adminCase + "/review", admin, "{\"revision\":" + revision + "}")).hasStatusOk();
    revision = json(get(adminCase, admin), "$.revision");
    assertThat(
            post(
                adminCase + "/evidence-requests",
                admin,
                "{\"revision\":%d,\"from\":\"CUSTOMER\",\"message\":\"Vui lòng gửi ảnh chỗ còn rò rỉ.\"}"
                    .formatted(revision)))
        .hasStatusOk();
    assertThat(get(adminCase, admin))
        .bodyJson()
        .extractingPath("$.row.status")
        .isEqualTo("AWAITING_EVIDENCE");
    assertThat(statement(customer, id, "Ảnh chụp chỗ rò rỉ sau khi sửa.", "customer"))
        .hasStatusOk();
    var detail = get(adminCase, admin);
    assertThat(detail).bodyJson().extractingPath("$.row.status").isEqualTo("UNDER_REVIEW");
    assertThat(detail)
        .bodyJson()
        .extractingPath("$.options.bookingDecisionRequired")
        .isEqualTo(true);
    int current = json(detail, "$.revision");

    // The suspended service needs a booking decision; a stale revision is a conflict.
    assertThat(post(adminCase + "/resolution", admin, resolution(current, null)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(post(adminCase + "/resolution", admin, resolution(current - 1, "RESUME")))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(post(adminCase + "/resolution", admin, resolution(current, "RESUME"))).hasStatusOk();
    assertThat(bookingStatus(booking)).isEqualTo("IN_PROGRESS");
    assertThat(post(adminCase + "/resolution", admin, resolution(current + 2, "RESUME")))
        .hasStatus(HttpStatus.CONFLICT);
    int resolved = json(get(adminCase, admin), "$.revision");
    assertThat(post(adminCase + "/close", admin, "{\"revision\":" + resolved + "}")).hasStatusOk();
    assertThat(get(workerCase, worker))
        .bodyJson()
        .extractingPath("$.summary.status")
        .isEqualTo("CLOSED");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM admin_audit_logs WHERE action IN ('DISPUTE_RESOLVED','DISPUTE_CLOSED')",
                Integer.class))
        .isEqualTo(2);
    // Both sides were told about the result.
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(DISTINCT recipient_id) FROM in_app_notifications WHERE event_key = ?",
                Integer.class,
                "dispute-case:" + id + ":resolved"))
        .isEqualTo(2);
  }

  @Test
  void concurrentResolutionsApplyOnlyOnce() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = startedBooking(customer, worker, 300_000);
    int id = json(openCase(customer, booking, "INCOMPLETE_SERVICE", true), "$.summary.id");
    String adminCase = "/api/v1/admin/disputes/" + id;
    int revision = json(get(adminCase, admin), "$.revision");
    var barrier = new CyclicBarrier(2);
    List<Future<Integer>> results = new ArrayList<>();
    try (var pool = Executors.newFixedThreadPool(2)) {
      for (String action : List.of("RESUME", "TERMINATE")) {
        results.add(
            pool.submit(() -> {
              barrier.await();
              return post(adminCase + "/resolution", admin, resolution(revision, action))
                  .getResponse()
                  .getStatus();
            }));
      }
      List<Integer> statuses = new ArrayList<>();
      for (var r : results) statuses.add(r.get());
      assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    }
    assertThat(bookingStatus(booking)).isIn("IN_PROGRESS", "TERMINATED");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM admin_audit_logs WHERE action = 'DISPUTE_RESOLVED'",
                Integer.class))
        .isOne();
  }

  // --- settings
  // ------------------------------------------------------------------------------------

  @Test
  void settingsAreValidatedVersionedAndAudited() {
    var list = get("/api/v1/admin/settings", admin);
    assertThat(list).hasStatusOk();
    String uri = "/api/v1/admin/settings/REVIEW_EDIT_DAYS";
    assertThat(
            put(
                uri,
                admin,
                "{\"value\":500,\"expectedVersion\":0,\"reason\":\"Thử giá trị sai.\"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(put(uri, admin, "{\"value\":10,\"expectedVersion\":3,\"reason\":\"Phiên bản cũ.\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(
            put(
                uri,
                admin,
                "{\"value\":10,\"expectedVersion\":0,\"reason\":\"Cho phép sửa đánh giá lâu hơn.\"}"))
        .hasStatusOk();
    assertThat(
            put(
                uri,
                admin,
                "{\"value\":12,\"expectedVersion\":0,\"reason\":\"Ghi đè đồng thời.\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(
            jdbc.queryForMap(
                "SELECT previous_value, new_value FROM system_setting_changes WHERE setting_key = 'REVIEW_EDIT_DAYS'"))
        .containsEntry("previous_value", "7")
        .containsEntry("new_value", "10");
    assertThat(get("/api/v1/admin/audit-logs?category=POLICY", admin))
        .bodyJson()
        .extractingPath("$.items[0].action")
        .isEqualTo("SETTING_CHANGED");
    String customer = customer("owner@example.com", "0902345678");
    assertThat(
            put(
                uri,
                customer,
                "{\"value\":11,\"expectedVersion\":1,\"reason\":\"Không có quyền.\"}"))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  // --- helpers
  // -------------------------------------------------------------------------------------

  private static String resolution(int revision, String bookingAction) {
    String booking = bookingAction == null ? "null" : "{\"action\":\"" + bookingAction + "\"}";
    return """
    {"revision":%d,"outcome":"PARTIALLY_UPHELD","summary":"Thợ quay lại khắc phục phần còn rò rỉ.",
     "booking":%s}
    """
        .formatted(revision, booking);
  }

  private MvcTestResult openCase(String token, int booking, String category, boolean suspend) {
    String data =
        """
        {"bookingId":%d,"category":"%s","description":"Vòi nước vẫn còn rò rỉ sau khi thợ sửa xong.",
         "desiredOutcome":"Thợ quay lại sửa","suspendService":%s}
        """
            .formatted(booking, category, suspend);
    var request =
        multipart(HttpMethod.POST, "/api/v1/customer/disputes")
            .file(
                new MockMultipartFile(
                    "case",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    data.getBytes(StandardCharsets.UTF_8)))
            .file(png("files"));
    request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return mvc.perform(request);
  }

  private MvcTestResult statement(String token, int id, String body, String side) {
    var request =
        multipart(HttpMethod.POST, "/api/v1/" + side + "/disputes/" + id + "/statements")
            .file(
                new MockMultipartFile(
                    "statement",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    ("{\"body\":\"" + body + "\"}").getBytes(StandardCharsets.UTF_8)));
    request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return mvc.perform(request);
  }

  private static Object metric(MvcTestResult report, String key) {
    List<Object> values = json(report, "$.metrics[?(@.key=='" + key + "')].value");
    return values.getFirst();
  }

  private long userId(String email) {
    return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
  }

  private String bookingStatus(int booking) {
    return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, booking);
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
    return jdbc.queryForObject(
        "SELECT id FROM bookings WHERE service_request_id = ?", Integer.class, request);
  }

  private String customer(String email, String phone) {
    assertThat(register(email, phone, "CUSTOMER")).hasStatus(HttpStatus.CREATED);
    return accessToken(login(email, PASSWORD));
  }

  private long publish(String token) {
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
        {"clientRequestId":"%s","categoryId":%d,"title":"Vòi nước bị rò rỉ",
         "description":"Vòi nước bồn rửa chén bị rỉ nước liên tục cả ngày",
         "addressId":%d,"scheduleType":"FLEXIBLE","estimatedBudget":500000}
        """
            .formatted(UUID.randomUUID(), plumbing, addressId);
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
