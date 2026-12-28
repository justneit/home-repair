package com.homerepair.booking;

import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.homerepair.booking.service.BackfilledScheduleRealigner;
import com.homerepair.chat.ChatCleanup;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.quotation.service.CustomerQuotationService;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.security.jwt.JwtProperties;
import com.homerepair.security.jwt.JwtService;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** End-to-end booking and service execution, from quotation acceptance to completion. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookingIntegrationTest extends AbstractIntegrationTest {
  private static final String REQUESTS = "/api/v1/customer/service-requests";
  private static final String CUSTOMER_BOOKINGS = "/api/v1/customer/bookings";
  private static final String JOBS = "/api/v1/worker/jobs";
  private static final String QUOTATIONS = "/api/v1/worker/quotations";
  private static final String WORKER_BOOKINGS = "/api/v1/worker/bookings";
  private static final String MANAGE = "/api/v1/worker/profile/manage";
  private static final String BA_DINH = "00004";

  @Autowired private UserService users;
  @Autowired private CustomerQuotationService customerQuotations;
  @Autowired private DataSource dataSource;
  @Autowired private ChatCleanup cleanup;
  @Autowired private com.homerepair.booking.service.BookingReminders reminders;
  @Autowired private JwtProperties jwtProperties;

  @Value("${local.server.port}")
  private int port;

  @Autowired private BackfilledScheduleRealigner realigner;

  private String admin;
  private long plumbing;

  @BeforeEach
  void setUp() {
    users.createUser("Kiểm duyệt", "admin@example.com", "0900000010", PASSWORD, Role.ADMIN);
    admin = accessToken(login("admin@example.com", PASSWORD));
    plumbing =
        jdbc.queryForObject(
            "SELECT id FROM service_categories WHERE name = 'Sửa chữa đường nước'", Long.class);
  }

  @Test
  void acceptanceCreatesBookingAndRunsTheFullServiceLifecycle() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer);
    String worker = approvedWorker("tho@example.com", "0912345678");
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);

    var availableJob = get(JOBS + "/" + request, worker);
    assertThat(availableJob).hasStatusOk();
    assertThat(availableJob).bodyJson().doesNotHavePath("$.destination");
    assertThat(availableJob).bodyJson().doesNotHavePath("$.customerContact.streetAddress");
    assertThat(get(QUOTATIONS + "/" + quotation, worker))
        .bodyJson()
        .doesNotHavePath("$.destination");

    var accepted = accept(customer, request, quotation, 1);
    assertThat(accepted).hasStatusOk();

    // Booking created automatically and atomically, with snapshots of the agreed terms.
    var list = get(REQUESTS + "/" + request + "/bookings", customer);
    assertThat(list).hasStatusOk();
    assertThat(list).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(list).bodyJson().extractingPath("$[0].status").isEqualTo("CONFIRMED");
    assertThat(list).bodyJson().extractingPath("$[0].price.total").isEqualTo(420_000);
    assertThat(list).bodyJson().extractingPath("$[0].price.inspectionFee").isEqualTo(50_000);
    assertThat(list).bodyJson().extractingPath("$[0].appointment.time").isEqualTo("09:00:00");
    assertThat(list).bodyJson().extractingPath("$[0].worker.phoneNumber").isEqualTo("0912345678");
    assertThat(list).bodyJson().doesNotHavePath("$[0].earnings");
    assertThat(list).bodyJson().doesNotHavePath("$[0].settlement.commissionAmount");
    int booking = json(list, "$[0].id");
    assertThat(list)
        .bodyJson()
        .extractingPath("$[0].actions")
        .asList()
        .contains("CANCEL", "PROPOSE_RESCHEDULE")
        .doesNotContain("REPORT_WORKER_NO_SHOW");
    assertThat(get(REQUESTS + "?status=ASSIGNED", customer))
        .bodyJson()
        .extractingPath("$.items[0].progress.bookingStatus")
        .isEqualTo("CONFIRMED");

    var workerList = get(WORKER_BOOKINGS + "?scope=UPCOMING", worker);
    assertThat(workerList).bodyJson().extractingPath("$.items[*].id").isEqualTo(List.of(booking));
    assertThat(workerList)
        .bodyJson()
        .extractingPath("$.items[0].estimatedProceeds")
        .isEqualTo(390_000);
    assertThat(get(WORKER_BOOKINGS + "/overview", worker))
        .bodyJson()
        .extractingPath("$.upcoming")
        .isEqualTo(1);
    String otherWorker = approvedWorker("navigation-stranger@example.com", "0912345671");
    assertThat(get(WORKER_BOOKINGS + "/" + booking, otherWorker)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/depart", otherWorker, null))
        .hasStatus(HttpStatus.NOT_FOUND);
    var detail = get(WORKER_BOOKINGS + "/" + booking, worker);
    assertThat(detail).bodyJson().extractingPath("$.destination.latitude").isEqualTo(21.031);
    assertThat(list).bodyJson().extractingPath("$[0].destination.longitude").isEqualTo(105.849);
    assertThat(detail)
        .bodyJson()
        .extractingPath("$.customerContact.contactPhone")
        .isEqualTo("0902345678");
    assertThat(detail).bodyJson().extractingPath("$.earnings.commissionAmount").isEqualTo(30_000);
    assertThat(detail).bodyJson().extractingPath("$.actions").asList().doesNotContain("DEPART");

    // Transitions must follow the workflow.
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/arrive", worker, null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_STATUS_CONFLICT");
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/depart", worker, null))
        .hasStatus(HttpStatus.CONFLICT);
    depart(worker, booking);
    assertThat(status(request)).isEqualTo("IN_PROGRESS");

    assertThat(
            post(
                WORKER_BOOKINGS + "/" + booking + "/adjustments",
                worker,
                """
                {"laborCost":400000,"materialCost":200000,"reason":"Cần thay thêm một đoạn ống."}
                """))
        .hasStatus(HttpStatus.BAD_REQUEST);
    // Adjustment after inspection: work cannot start before the customer decides.
    var proposed =
        withEvidence(
            WORKER_BOOKINGS + "/" + booking + "/adjustments",
            worker,
            """
            {"laborCost":400000,"materialCost":200000,
             "reason":"Ống bị nứt thêm một đoạn trong tường, cần thay thêm 2 m ống."}
            """);
    assertThat(proposed).hasStatusOk();
    int adjustment = json(proposed, "$.adjustments[0].id");
    assertThat(
            get(
                CUSTOMER_BOOKINGS + "/" + booking + "/adjustments/" + adjustment + "/evidence",
                customer))
        .hasStatusOk();
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/start", worker, null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_ADJUSTMENT_PENDING");
    assertThat(get(CUSTOMER_BOOKINGS + "/" + booking, customer))
        .bodyJson()
        .extractingPath("$.actions")
        .asList()
        .contains("RESPOND_ADJUSTMENT");
    // Only the customer decides; the worker cannot approve their own proposal.
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + booking + "/adjustments/" + adjustment + "/approve",
                worker,
                null))
        .hasStatus(HttpStatus.FORBIDDEN);
    jdbc.update(
        "UPDATE worker_wallets SET status='FROZEN' WHERE worker_profile_id=(SELECT worker_profile_id FROM bookings WHERE id=?)",
        booking);
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + booking + "/adjustments/" + adjustment + "/approve",
                customer,
                null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("WORKER_FINANCIALLY_RESTRICTED");
    assertThat(get(CUSTOMER_BOOKINGS + "/" + booking, customer))
        .bodyJson()
        .extractingPath("$.price.total")
        .isEqualTo(420_000);
    jdbc.update(
        "UPDATE worker_wallets SET status='ACTIVE' WHERE worker_profile_id=(SELECT worker_profile_id FROM bookings WHERE id=?)",
        booking);
    var approved =
        post(
            CUSTOMER_BOOKINGS + "/" + booking + "/adjustments/" + adjustment + "/approve",
            customer,
            null);
    assertThat(approved).hasStatusOk();
    assertThat(approved).bodyJson().extractingPath("$.price.total").isEqualTo(600_000);
    assertThat(approved).bodyJson().extractingPath("$.price.version").isEqualTo(2);
    assertThat(approved).bodyJson().extractingPath("$.quotation.total").isEqualTo(420_000);
    assertThat(approved)
        .bodyJson()
        .extractingPath("$.adjustments[0].previousTotal")
        .isEqualTo(420_000);
    assertThat(approved).bodyJson().extractingPath("$.adjustments[0].status").isEqualTo("APPROVED");

    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/start", worker, null)).hasStatusOk();
    assertThat(submitCompletion(worker, booking)).hasStatusOk();
    var review = get(CUSTOMER_BOOKINGS + "/" + booking, customer);
    assertThat(review).bodyJson().extractingPath("$.status").isEqualTo("AWAITING_CONFIRMATION");
    assertThat(review).bodyJson().extractingPath("$.reports[0].photos.length()").isEqualTo(2);
    assertThat(review).bodyJson().extractingPath("$.reports[0].total").isEqualTo(600_000);
    assertThat(review)
        .bodyJson()
        .extractingPath("$.reports[0].warrantyInfo")
        .isEqualTo("Bảo hành 3 tháng.");

    // Completion photos are private to the booking's parties.
    int photo = json(review, "$.reports[0].photos[0].id");
    var file = get(CUSTOMER_BOOKINGS + "/" + booking + "/photos/" + photo, customer);
    assertThat(file).hasStatusOk();
    assertThat(file.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    assertThat(get(WORKER_BOOKINGS + "/" + booking + "/photos/" + photo, worker)).hasStatusOk();
    String stranger = approvedWorker("khac@example.com", "0912345679");
    assertThat(get(WORKER_BOOKINGS + "/" + booking + "/photos/" + photo, stranger))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(WORKER_BOOKINGS + "/" + booking, stranger)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/dispute", stranger, reason()))
        .hasStatus(HttpStatus.NOT_FOUND);
    String otherCustomer = customer("other@example.com", "0902345679");
    assertThat(get(CUSTOMER_BOOKINGS + "/" + booking, otherCustomer))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(CUSTOMER_BOOKINGS + "/" + booking + "/completion/confirm", otherCustomer, null))
        .hasStatus(HttpStatus.NOT_FOUND);

    for (int hours : List.of(2, 24, 48, 72)) {
      jdbc.update(
          "UPDATE bookings SET completion_submitted_at=UTC_TIMESTAMP()-INTERVAL ? HOUR WHERE id=?",
          hours,
          booking);
      reminders.send();
      reminders.send();
    }
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM in_app_notifications WHERE event_key LIKE ?",
                Integer.class,
                "booking:" + booking + ":review:%"))
        .isEqualTo(4);
    assertThat(get("/api/v1/admin/bookings?status=OVERDUE_CONFIRMATION", admin))
        .bodyJson()
        .extractingPath("$.items[0].id")
        .isEqualTo(booking);
    // Unresolved issue: back to work, then a new report.
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + booking + "/completion/report-issue",
                customer,
                "{\"reason\":\"Vẫn còn rỉ nước ở chân vòi.\"}"))
        .bodyJson()
        .extractingPath("$.status")
        .isEqualTo("IN_PROGRESS");
    var revisit =
        post(
            CUSTOMER_BOOKINGS + "/" + booking + "/reschedules",
            customer,
            reschedule(future(5), "10:00"));
    assertThat(revisit).hasStatusOk();
    int proposal = json(revisit, "$.reschedules[0].id");
    assertThat(submitCompletion(worker, booking)).hasStatus(HttpStatus.CONFLICT);
    assertThat(
            post(
                WORKER_BOOKINGS + "/" + booking + "/reschedules/" + proposal + "/accept",
                worker,
                null))
        .hasStatusOk();
    assertThat(submitCompletion(worker, booking)).hasStatus(HttpStatus.CONFLICT);
    moveToPast(booking);
    assertThat(submitCompletion(worker, booking)).hasStatusOk();

    var confirmed = post(CUSTOMER_BOOKINGS + "/" + booking + "/completion/confirm", customer, null);
    assertThat(confirmed).hasStatusOk();
    assertThat(confirmed).bodyJson().extractingPath("$.status").isEqualTo("AWAITING_PAYMENT");
    assertThat(confirmed).bodyJson().extractingPath("$.paymentStatus").isEqualTo("PENDING");
    assertThat(confirmed)
        .bodyJson()
        .extractingPath("$.settlement.payableAmount")
        .isEqualTo(600_000);
    assertThat(confirmed).bodyJson().extractingPath("$.settlement.commissionAmount").isNull();
    assertThat(confirmed)
        .bodyJson()
        .extractingPath("$.reports[*].status")
        .isEqualTo(List.of("ISSUE_REPORTED", "CONFIRMED"));
    // 10% of the approved labor cost only (materials excluded), with the preserved rate.
    var settled = get(WORKER_BOOKINGS + "/" + booking, worker);
    assertThat(settled)
        .bodyJson()
        .extractingPath("$.settlement.commissionAmount")
        .isEqualTo(40_000);
    assertThat(settled).bodyJson().extractingPath("$.settlement.workerProceeds").isEqualTo(560_000);
    assertThat(settled).bodyJson().extractingPath("$.settlement.commissionRate").isEqualTo(0.1);
    assertThat(status(request)).isEqualTo("AWAITING_PAYMENT");
    assertThat(post(CUSTOMER_BOOKINGS + "/" + booking + "/completion/confirm", customer, null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_STATUS_CONFLICT");
    assertThat(
            jdbc.queryForList(
                "SELECT action FROM service_request_events WHERE service_request_id = ? ORDER BY id",
                String.class,
                request))
        .containsExactly("CREATED", "WORKER_ASSIGNED", "SERVICE_STARTED", "WORK_CONFIRMED");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM booking_events WHERE booking_id = ? AND actor_role = 'WORKER'",
                Integer.class,
                booking))
        .isGreaterThanOrEqualTo(6);
  }

  @Test
  void workerCanCheckInAnHourEarlyButStillNeedsCustomerCode() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    int booking = book(customer, worker, publish(customer), future(2), "09:00");
    jdbc.update(
        """
        UPDATE bookings SET starts_at = UTC_TIMESTAMP(6) + INTERVAL 1 HOUR,
                            ends_at = UTC_TIMESTAMP(6) + INTERVAL 150 MINUTE
        WHERE id = ?
        """,
        booking);
    String url = WORKER_BOOKINGS + "/" + booking;
    assertThat(post(url + "/depart", worker, null))
        .bodyJson()
        .extractingPath("$.actions")
        .asList()
        .contains("ARRIVE");
    assertThat(post(url + "/arrive", worker, null))
        .bodyJson()
        .extractingPath("$.status")
        .isEqualTo("ON_THE_WAY");
    assertThat(post(url + "/start", worker, null)).hasStatus(HttpStatus.CONFLICT);
    assertThat(post(url + "/no-show", worker, reason())).hasStatus(HttpStatus.CONFLICT);
    String code = json(get(CUSTOMER_BOOKINGS + "/" + booking, customer), "$.arrivalCode");
    assertThat(post(url + "/arrive", worker, "{\"code\":\"" + code + "\"}"))
        .bodyJson()
        .extractingPath("$.status")
        .isEqualTo("ARRIVED");
  }

  @Test
  void customerCanFindInspectionFeeAndOnlyCustomerCanReadArrivalCode() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    long request = publish(customer);
    int booking = book(customer, worker, request, future(2), "09:00");
    moveToPast(booking);
    String url = WORKER_BOOKINGS + "/" + booking;
    String own = CUSTOMER_BOOKINGS + "/" + booking;
    long application =
        jdbc.queryForObject(
            "SELECT current_application_id FROM worker_profiles WHERE id=(SELECT worker_profile_id FROM bookings WHERE id=?)",
            Long.class,
            booking);
    assertThat(
            post("/api/v1/admin/worker-verifications/" + application + "/revoke", admin, reason()))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("WORKER_HAS_OPEN_BOOKINGS");
    assertThat(post(own + "/request-contact", customer, null)).hasStatusOk();
    assertThat(post(own + "/request-contact", customer, null)).hasStatus(HttpStatus.CONFLICT);
    assertThat(post(url + "/depart", worker, null)).hasStatusOk();
    assertThat(post(url + "/arrive", worker, null)).bodyJson().doesNotHavePath("$.arrivalCode");
    String code = json(get(own, customer), "$.arrivalCode");
    assertThat(code).matches("[0-9]{6}");
    assertThat(post(url + "/start", worker, null)).hasStatus(HttpStatus.CONFLICT);
    assertThat(post(url + "/arrive", worker, "{\"code\":\"" + code + "\"}")).hasStatusOk();
    assertThat(post(url + "/arrive", worker, "{\"code\":\"" + code + "\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(post(own + "/decline", customer, reason()))
        .bodyJson()
        .extractingPath("$.settlement.payableAmount")
        .isEqualTo(50_000);
    assertThat(get(REQUESTS + "?status=AWAITING_PAYMENT", customer))
        .bodyJson()
        .extractingPath("$.items[0].status")
        .isEqualTo("TERMINATED");
  }

  @Autowired private com.homerepair.booking.service.WorkflowExpiry expiry;

  @Test
  void automaticExpiryReleasesProposalsAndUnusedBookings() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    long request = publish(customer);
    int booking = book(customer, worker, request, future(3), "09:00");
    String url = CUSTOMER_BOOKINGS + "/" + booking;
    assertThat(post(url + "/reschedules", customer, reschedule(future(4), "10:00"))).hasStatusOk();
    jdbc.update(
        "UPDATE booking_reschedules SET created_at=UTC_TIMESTAMP()-INTERVAL 25 HOUR WHERE booking_id=?",
        booking);
    expiry.run();
    var current = get(url, customer);
    assertThat(current).bodyJson().extractingPath("$.reschedules[0].status").isEqualTo("EXPIRED");
    assertThat(current).bodyJson().extractingPath("$.appointment.date").isEqualTo(future(3));
    jdbc.update(
        "UPDATE bookings SET starts_at=UTC_TIMESTAMP()-INTERVAL 30 HOUR,ends_at=UTC_TIMESTAMP()-INTERVAL 28 HOUR WHERE id=?",
        booking);
    expiry.run();
    expiry.run();
    assertThat(status(request)).isEqualTo("WORKER_CANCELLED");
    assertThat(get(url, customer))
        .bodyJson()
        .extractingPath("$.closure.reason")
        .isEqualTo("INACTIVE");
    assertThat(
            jdbc.queryForObject(
                "SELECT status FROM commission_reservations WHERE booking_id=?",
                String.class,
                booking))
        .isEqualTo("RELEASED");
  }

  @Test
  void expiredQuoteCannotBeAccepted() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    long request = publish(customer);
    int quote = quote(worker, request, 300_000, future(3), "09:00", 90);
    jdbc.update(
        "UPDATE quotations SET appointment_date=CURRENT_DATE-INTERVAL 2 DAY WHERE id=?", quote);
    assertThat(get(REQUESTS + "/" + request + "/quotations", customer))
        .bodyJson()
        .extractingPath("$[0].unavailableReason")
        .isEqualTo("EXPIRED");
    assertThat(accept(customer, request, quote, 1))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("QUOTATION_EXPIRED");
    assertThat(status(request)).isEqualTo("OPEN");
    expiry.run();
    assertThat(get(REQUESTS + "/" + request, customer))
        .bodyJson()
        .extractingPath("$.editable")
        .isEqualTo(true);
    assertThat(get(REQUESTS + "/" + request + "/quotations", customer))
        .bodyJson()
        .extractingPath("$[0].closedReason")
        .isEqualTo("EXPIRED");
    quote(worker, request, 300_000, future(4), "10:00", 90);
    jdbc.update(
        "UPDATE service_requests SET updated_at=UTC_TIMESTAMP()-INTERVAL 8 DAY WHERE id=?",
        request);
    expiry.run();
    assertThat(status(request)).isEqualTo("EXPIRED");
    assertThat(
            jdbc.queryForObject(
                "SELECT active_quotation_count FROM service_requests WHERE id=?",
                Integer.class,
                request))
        .isZero();
  }

  @Test
  void preventsOverlappingAppointmentsAndKeepsAcceptanceAtomic() throws Exception {
    String first = customer("owner@example.com", "0902345678");
    String second = customer("other@example.com", "0902345679");
    long firstRequest = publish(first);
    long secondRequest = publish(second);
    String worker = approvedWorker("tho@example.com", "0912345678");
    int firstQuote = quote(worker, firstRequest, 300_000, future(3), "09:00", 120);
    int overlapping = quote(worker, secondRequest, 300_000, future(3), "10:00", 60);

    assertThat(accept(first, firstRequest, firstQuote, 1)).hasStatusOk();

    // The customer sees why the overlapping quotation cannot be accepted, and acceptance fails
    // without assigning the worker or creating a booking.
    var received = get(REQUESTS + "/" + secondRequest + "/quotations", second);
    assertThat(received).bodyJson().extractingPath("$[0].acceptable").isEqualTo(false);
    assertThat(received)
        .bodyJson()
        .extractingPath("$[0].unavailableReason")
        .isEqualTo("SCHEDULE_CONFLICT");
    assertThat(accept(second, secondRequest, overlapping, 1))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_SCHEDULE_CONFLICT");
    assertThat(status(secondRequest)).isEqualTo("OPEN");
    assertThat(
            jdbc.queryForObject(
                "SELECT status FROM quotations WHERE id = ?", String.class, overlapping))
        .isEqualTo("SUBMITTED");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isEqualTo(1);

    // New quotations may not overlap a confirmed booking either.
    String third = customer("third@example.com", "0902345670");
    long thirdRequest = publish(third);
    var rejected =
        post(
            JOBS + "/" + thirdRequest + "/quotations",
            worker,
            quotation(300_000, future(3), "10:30", 60));
    assertThat(rejected).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(rejected).bodyJson().hasPath("$.fieldErrors.appointmentDate");
    assertThat(
            post(
                JOBS + "/" + thirdRequest + "/quotations",
                worker,
                quotation(300_000, future(3), "11:10", 60)))
        .hasStatus(HttpStatus.BAD_REQUEST);
    int later = quote(worker, thirdRequest, 300_000, future(3), "14:00", 60);
    assertThat(accept(third, thirdRequest, later, 1)).hasStatusOk();
    int firstBooking = bookingId(firstRequest);
    int laterBooking = bookingId(thirdRequest);

    // Rescheduling: conflicts are rejected, the other party must confirm, history is kept.
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + firstBooking + "/reschedules",
                first,
                reschedule(future(3), "13:30")))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_SCHEDULE_CONFLICT");
    var proposed =
        post(
            CUSTOMER_BOOKINGS + "/" + firstBooking + "/reschedules",
            first,
            reschedule(future(4), "08:00"));
    assertThat(proposed).hasStatusOk();
    int rescheduleId = json(proposed, "$.reschedules[0].id");
    assertThat(proposed).bodyJson().extractingPath("$.appointment.date").isEqualTo(future(3));
    assertThat(
            post(
                CUSTOMER_BOOKINGS + "/" + firstBooking + "/reschedules/" + rescheduleId + "/accept",
                first,
                null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_STATUS_CONFLICT");
    assertThat(post(WORKER_BOOKINGS + "/" + firstBooking + "/depart", worker, null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_RESCHEDULE_PENDING");
    var moved =
        post(
            WORKER_BOOKINGS + "/" + firstBooking + "/reschedules/" + rescheduleId + "/accept",
            worker,
            null);
    assertThat(moved).hasStatusOk();
    assertThat(moved).bodyJson().extractingPath("$.appointment.date").isEqualTo(future(4));
    assertThat(moved).bodyJson().extractingPath("$.appointment.time").isEqualTo("08:00:00");
    assertThat(moved).bodyJson().extractingPath("$.reschedules[0].status").isEqualTo("ACCEPTED");
    assertThat(moved)
        .bodyJson()
        .extractingPath("$.reschedules[0].previousTime")
        .isEqualTo("09:00:00");

    // The freed slot can now be used; a worker proposal is answered by the customer.
    var workerProposal =
        post(
            WORKER_BOOKINGS + "/" + laterBooking + "/reschedules",
            worker,
            reschedule(future(3), "09:00"));
    assertThat(workerProposal).hasStatusOk();
    int workerReschedule = json(workerProposal, "$.reschedules[0].id");
    var rejectedProposal =
        post(
            CUSTOMER_BOOKINGS + "/" + laterBooking + "/reschedules/" + workerReschedule + "/reject",
            third,
            "{\"note\":\"Buổi sáng tôi đi làm.\"}");
    assertThat(rejectedProposal)
        .bodyJson()
        .extractingPath("$.reschedules[0].status")
        .isEqualTo("REJECTED");
    assertThat(rejectedProposal)
        .bodyJson()
        .extractingPath("$.appointment.time")
        .isEqualTo("14:00:00");

    // The calendar range lists both appointments in order.
    assertThat(get(WORKER_BOOKINGS + "?from=" + future(3) + "&to=" + future(4), worker))
        .bodyJson()
        .extractingPath("$.items[*].id")
        .isEqualTo(List.of(laterBooking, firstBooking));
  }

  @Test
  void workerCancellationLetsTheCustomerReopenAndChooseAnotherWorker() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer);
    String worker = approvedWorker("tho@example.com", "0912345678");
    String other = approvedWorker("tho2@example.com", "0912345671");
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    assertThat(accept(customer, request, quotation, 1)).hasStatusOk();
    int booking = bookingId(request);

    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/cancel", worker, "{\"reason\":\"x\"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    var cancelled =
        post(
            WORKER_BOOKINGS + "/" + booking + "/cancel",
            worker,
            "{\"reason\":\"Tôi bị ốm, không thể đến.\"}");
    assertThat(cancelled).bodyJson().extractingPath("$.status").isEqualTo("CANCELLED");
    assertThat(cancelled)
        .bodyJson()
        .extractingPath("$.closure.reason")
        .isEqualTo("WORKER_CANCELLED");
    assertThat(cancelled).bodyJson().doesNotHavePath("$.customerContact.contactPhone");
    assertThat(cancelled).bodyJson().doesNotHavePath("$.destination.latitude");
    assertThat(get(WORKER_BOOKINGS + "/" + booking, worker))
        .bodyJson()
        .doesNotHavePath("$.destination.latitude");
    assertThat(get(QUOTATIONS + "/" + quotation, worker))
        .bodyJson()
        .doesNotHavePath("$.customerContact.contactPhone");

    var detail = get(REQUESTS + "/" + request, customer);
    assertThat(detail).bodyJson().extractingPath("$.status").isEqualTo("WORKER_CANCELLED");
    assertThat(detail).bodyJson().extractingPath("$.reopenable").isEqualTo(true);
    assertThat(detail).bodyJson().extractingPath("$.cancellable").isEqualTo(true);

    var reopened =
        post(
            REQUESTS + "/" + request + "/reopen",
            customer,
            "{\"preferredAt\":\"" + future(2) + "T14:00\"}");
    assertThat(reopened).bodyJson().extractingPath("$.schedule.preferredDate").isEqualTo(future(2));
    assertThat(reopened).hasStatusOk();
    assertThat(reopened).bodyJson().extractingPath("$.status").isEqualTo("OPEN");
    assertThat(reopened).bodyJson().extractingPath("$.acceptedQuotationId").isNull();
    assertThat(post(REQUESTS + "/" + request + "/reopen", customer, null))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(get(QUOTATIONS + "/" + quotation, worker))
        .bodyJson()
        .extractingPath("$.closedReason")
        .isEqualTo("BOOKING_CANCELLED");

    int second = quote(other, request, 350_000, future(5), "10:00", 60);
    assertThat(accept(customer, request, second, 1)).hasStatusOk();
    var bookings = get(REQUESTS + "/" + request + "/bookings", customer);
    assertThat(bookings)
        .bodyJson()
        .extractingPath("$[*].status")
        .isEqualTo(List.of("CONFIRMED", "CANCELLED"));
    assertThat(status(request)).isEqualTo("ASSIGNED");

    // Customer cancellation ends the request; nothing is charged.
    int current = json(bookings, "$[0].id");
    var customerCancelled =
        post(
            CUSTOMER_BOOKINGS + "/" + current + "/cancel",
            customer,
            "{\"reason\":\"Tôi đã tự sửa được.\"}");
    assertThat(customerCancelled)
        .bodyJson()
        .extractingPath("$.paymentStatus")
        .isEqualTo("NOT_REQUIRED");
    assertThat(status(request)).isEqualTo("CANCELLED");
    assertThat(post(REQUESTS + "/" + request + "/reopen", customer, null))
        .hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void noShowsTerminationsAndDisputes() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");

    // Worker no-show: only after the grace period; the request can be reopened.
    long late = publish(customer);
    int lateBooking = book(customer, worker, late, future(2), "09:00");
    assertThat(post(CUSTOMER_BOOKINGS + "/" + lateBooking + "/no-show", customer, reason()))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_ACTION_TOO_EARLY");
    moveToPast(lateBooking);
    assertThat(get(CUSTOMER_BOOKINGS + "/" + lateBooking, customer))
        .bodyJson()
        .extractingPath("$.actions")
        .asList()
        .contains("REPORT_WORKER_NO_SHOW");
    assertThat(post(CUSTOMER_BOOKINGS + "/" + lateBooking + "/no-show", customer, reason()))
        .bodyJson()
        .extractingPath("$.closure.reason")
        .isEqualTo("WORKER_NO_SHOW");
    assertThat(status(late)).isEqualTo("WORKER_CANCELLED");

    // Customer no-show: reported by the worker on site.
    long absent = publish(customer);
    int absentBooking = book(customer, worker, absent, future(2), "13:00");
    moveToPast(absentBooking);
    String url = WORKER_BOOKINGS + "/" + absentBooking;
    assertThat(post(url + "/depart", worker, null)).hasStatusOk();
    assertThat(post(url + "/arrive", worker, null)).hasStatusOk();
    assertThat(post(url + "/no-show", worker, reason())).hasStatus(HttpStatus.CONFLICT);
    jdbc.update(
        "UPDATE bookings SET check_in_at=UTC_TIMESTAMP()-INTERVAL 16 MINUTE WHERE id=?",
        absentBooking);
    assertThat(post(WORKER_BOOKINGS + "/" + absentBooking + "/no-show", worker, reason()))
        .bodyJson()
        .extractingPath("$.closure.reason")
        .isEqualTo("CUSTOMER_NO_SHOW");
    assertThat(status(absent)).isEqualTo("CANCELLED");

    // A unilateral termination after rejection cannot charge the customer.
    long rejected = publish(customer);
    int rejectedBooking = book(customer, worker, rejected, future(3), "09:00");
    depart(worker, rejectedBooking);
    assertThat(
            post(
                WORKER_BOOKINGS + "/" + rejectedBooking + "/terminate",
                worker,
                "{\"type\":\"ADJUSTMENT_REJECTED\",\"reason\":\"Khách không đồng ý giá mới.\"}"))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("BOOKING_STATUS_CONFLICT");
    int adjustment =
        json(
            withEvidence(
                WORKER_BOOKINGS + "/" + rejectedBooking + "/adjustments",
                worker,
                "{\"laborCost\":900000,\"materialCost\":0,\"reason\":\"Cần thay toàn bộ bộ vòi sen.\"}"),
            "$.adjustments[0].id");
    var afterReject =
        post(
            CUSTOMER_BOOKINGS + "/" + rejectedBooking + "/adjustments/" + adjustment + "/reject",
            customer,
            "{\"note\":\"Giá quá cao.\"}");
    assertThat(afterReject).bodyJson().extractingPath("$.price.total").isEqualTo(420_000);
    assertThat(afterReject)
        .bodyJson()
        .extractingPath("$.adjustments[0].decisionNote")
        .isEqualTo("Giá quá cao.");
    var terminated =
        post(
            WORKER_BOOKINGS + "/" + rejectedBooking + "/terminate",
            worker,
            "{\"type\":\"ADJUSTMENT_REJECTED\",\"reason\":\"Khách không đồng ý giá mới.\"}");
    assertThat(terminated).bodyJson().extractingPath("$.status").isEqualTo("TERMINATED");
    assertThat(terminated).bodyJson().extractingPath("$.paymentStatus").isEqualTo("NOT_REQUIRED");
    assertThat(status(rejected)).isEqualTo("TERMINATED");

    // Unable to repair: no inspection fee.
    long unable = publish(customer);
    int unableBooking = book(customer, worker, unable, future(4), "09:00");
    depart(worker, unableBooking);
    var stopped =
        post(
            WORKER_BOOKINGS + "/" + unableBooking + "/terminate",
            worker,
            "{\"type\":\"UNABLE_TO_REPAIR\",\"reason\":\"Cần linh kiện chính hãng không có sẵn.\"}");
    assertThat(stopped).bodyJson().extractingPath("$.paymentStatus").isEqualTo("NOT_REQUIRED");
    assertThat(stopped).bodyJson().extractingPath("$.settlement").isNull();

    // Dispute while in progress: no automatic resolution.
    long disputed = publish(customer);
    int disputedBooking = book(customer, worker, disputed, future(5), "09:00");
    depart(worker, disputedBooking);
    assertThat(post(WORKER_BOOKINGS + "/" + disputedBooking + "/start", worker, null))
        .hasStatusOk();
    var dispute = post(CUSTOMER_BOOKINGS + "/" + disputedBooking + "/dispute", customer, reason());
    assertThat(dispute).bodyJson().extractingPath("$.status").isEqualTo("DISPUTED");
    assertThat(dispute).bodyJson().extractingPath("$.actions.length()").isEqualTo(0);
    assertThat(status(disputed)).isEqualTo("DISPUTED");
    assertThat(post(WORKER_BOOKINGS + "/" + disputedBooking + "/cancel", worker, reason()))
        .hasStatus(HttpStatus.CONFLICT);

    // Unavailable workers still manage existing commitments.
    assertThat(put(MANAGE + "/availability", worker, "{\"availability\":\"UNAVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get(WORKER_BOOKINGS + "?scope=HISTORY", worker))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(5);
  }

  @Test
  void backfillCreatesMissingBookingsForPreviouslyAcceptedQuotations() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer);
    String worker = approvedWorker("tho@example.com", "0912345678");
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    assertThat(accept(customer, request, quotation, 1)).hasStatusOk();
    // Simulate data from before the booking module: an ASSIGNED request without a booking.
    jdbc.update("DELETE FROM commission_reservations");
    jdbc.update("UPDATE worker_wallets SET reserved_commission = 0");
    jdbc.update("DELETE FROM booking_events");
    jdbc.update("DELETE FROM bookings");

    try (var connection = dataSource.getConnection()) {
      ScriptUtils.executeSqlScript(
          connection,
          new ClassPathResource(
              "db/migration/V20261205100100__backfill_bookings_for_assigned_requests.sql"));
      ScriptUtils.executeSqlScript(
          connection,
          new ClassPathResource(
              "db/migration/V20261205100100__backfill_bookings_for_assigned_requests.sql"));
    }
    // Runs at startup; the second run finds nothing left to fix.
    assertThat(realigner.realign()).isEqualTo(1);
    assertThat(realigner.realign()).isZero();

    var list = get(REQUESTS + "/" + request + "/bookings", customer);
    assertThat(list).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(list).bodyJson().extractingPath("$[0].status").isEqualTo("CONFIRMED");
    assertThat(list).bodyJson().extractingPath("$[0].appointment.date").isEqualTo(future(3));
    assertThat(list).bodyJson().extractingPath("$[0].appointment.time").isEqualTo("09:00:00");
    assertThat(list).bodyJson().extractingPath("$[0].price.total").isEqualTo(420_000);
    assertThat(list).bodyJson().extractingPath("$[0].events[0].actorRole").isEqualTo("SYSTEM");
    // The UTC instant matches the Vietnam local appointment.
    String startsAt = json(list, "$[0].appointment.startsAt");
    assertThat(startsAt).startsWith(future(3) + "T02:00:00");
    int booking = json(list, "$[0].id");
    moveToPast(booking);
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/depart", worker, null)).hasStatusOk();
  }

  @Test
  void concurrentAcceptancesForOneWorkerCreateOnlyNonOverlappingBookings() throws Exception {
    String worker = approvedWorker("tho@example.com", "0912345678");
    List<AuthenticatedUser> customers = new ArrayList<>();
    List<long[]> targets = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      String email = "owner" + i + "@example.com";
      String token = customer(email, "090234567" + i);
      long request = publish(token);
      int quotation = quote(worker, request, 300_000 + i, future(3), "09:00", 60);
      long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
      long session =
          jdbc.queryForObject("SELECT session_version FROM users WHERE id = ?", Long.class, id);
      customers.add(new AuthenticatedUser(id, Role.CUSTOMER, session));
      targets.add(new long[] {request, quotation});
    }

    CyclicBarrier barrier = new CyclicBarrier(customers.size());
    List<Future<Object>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(customers.size())) {
      for (int i = 0; i < customers.size(); i++) {
        var principal = customers.get(i);
        long[] target = targets.get(i);
        futures.add(
            executor.submit(() -> {
              barrier.await();
              try {
                return customerQuotations.accept(principal, target[0], target[1], 1);
              } catch (ApiException ex) {
                return ex.getErrorCode();
              }
            }));
      }
    }
    List<Object> results = new ArrayList<>();
    for (var future : futures) results.add(future.get());
    assertThat(results.stream().filter(result -> !(result instanceof ErrorCode))).hasSize(1);
    assertThat(results.stream().filter(ErrorCode.class::isInstance))
        .allMatch(code -> code == ErrorCode.BOOKING_SCHEDULE_CONFLICT);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bookings", Integer.class)).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM service_requests WHERE status = 'ASSIGNED'", Integer.class))
        .isEqualTo(1);
  }

  // --- helpers ---------------------------------------------------------------------------------

  @Test
  void realtimeChatPersistsBeforeDeliveryAndReconcilesAfterReconnect() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    String outsider = customer("other@example.com", "0902345679");
    long request = publish(customer);
    assertThat(get("/api/v1/notifications", worker))
        .bodyJson()
        .extractingPath("$.items[0].title")
        .isEqualTo("Có yêu cầu dịch vụ phù hợp");
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    int id = conversationId(customer);
    String messages = chatMessages(id);

    try (var owner = new StompPeer(customer);
        var provider = new StompPeer(worker)) {
      var clientId = UUID.randomUUID();
      owner.send(id, quotation, clientId, "Trao đổi riêng");
      String ack = owner.awaitFrame("subscription:chat-acks");
      int messageId = com.jayway.jsonpath.JsonPath.read(payload(ack), "$.messageId");
      assertThat(provider.awaitFrame("\n\nchat")).contains("subscription:changes");
      assertThat(provider.awaitFrame("\n\nnotifications")).contains("subscription:changes");
      assertThat(get(messages, worker))
          .bodyJson()
          .extractingPath("$.messages.items[0].body")
          .isEqualTo("Trao đổi riêng");
      assertThat(get("/api/v1/chat/unread", worker))
          .bodyJson()
          .extractingPath("$.unread")
          .isEqualTo(1);
      assertThat(get("/api/v1/notifications", worker))
          .bodyJson()
          .extractingPath("$.items[0].title")
          .isEqualTo("Bạn có tin nhắn mới");
      assertThat(get("/api/v1/notifications", worker).getResponse().getContentAsString())
          .doesNotContain("Trao đổi riêng");
      assertThat(
              put(messages.replace("/messages", "/read") + "?through=" + messageId, worker, null))
          .hasStatus(HttpStatus.NO_CONTENT);
      assertThat(get("/api/v1/chat/unread", worker))
          .bodyJson()
          .extractingPath("$.unread")
          .isEqualTo(0);
      assertThat(get(messages, customer))
          .bodyJson()
          .extractingPath("$.conversation.peerReadId")
          .isEqualTo(messageId);
      assertThat(sendChat(customer, id, quotation, clientId, "Trao đổi riêng", null))
          .bodyJson()
          .extractingPath("$.id")
          .isEqualTo(messageId);
      assertThat(get(messages, outsider)).hasStatus(HttpStatus.NOT_FOUND);
      assertThat(sendChat(outsider, id, quotation, UUID.randomUUID(), "Không được gửi", null))
          .hasStatus(HttpStatus.NOT_FOUND);
    }

    try (var unauthorized = new StompPeer(outsider)) {
      unauthorized.send(id, quotation, UUID.randomUUID(), "Không được gửi");
      assertThat(unauthorized.awaitFrame("subscription:chat-acks")).contains("NOT_FOUND");
      unauthorized.frame("SUBSCRIBE\nid:intrusion\ndestination:/queue/changes\n\n");
      assertThat(unauthorized.awaitFrame("CLOSED:1008")).isEqualTo("CLOSED:1008");
    }
    assertThat(
            sendChat(
                customer,
                id,
                quotation,
                UUID.randomUUID(),
                "Tin nhắn gửi khi thợ ngắt kết nối",
                null))
        .hasStatusOk();
    try (var reconnected = new StompPeer(worker)) {
      assertThat(get(messages, worker))
          .bodyJson()
          .extractingPath("$.messages.items[*].body")
          .isEqualTo(List.of("Tin nhắn gửi khi thợ ngắt kết nối", "Trao đổi riêng"));
      reconnected.send(id, quotation, UUID.randomUUID(), "Tôi đã nhận được");
      assertThat(reconnected.awaitFrame("subscription:chat-acks")).contains("messageId");
    }

    var notices = get("/api/v1/notifications?filter=UNREAD", worker);
    int notice = json(notices, "$.items[0].id");
    assertThat(put("/api/v1/notifications/" + notice + "/read", outsider, null))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get("/api/v1/notifications?filter=UNREAD", worker))
        .bodyJson()
        .extractingPath("$.items[0].id")
        .isEqualTo(notice);
    assertThat(put("/api/v1/notifications/read", worker, null)).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get("/api/v1/notifications/unread", worker))
        .bodyJson()
        .extractingPath("$.unread")
        .isEqualTo(0);
  }

  @Test
  void graceArchivePurgeAndOrphanCleanupPreserveBusinessRecords() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    String outsider = customer("other@example.com", "0902345679");
    long request = publish(customer);
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    int id = conversationId(customer);
    String messages = chatMessages(id);
    assertThat(accept(customer, request, quotation, 1)).hasStatusOk();
    int booking = bookingId(request);
    assertThat(conversationId(customer)).isEqualTo(id);
    setBookingStatus(booking, "AWAITING_PAYMENT", 0);
    assertThat(get(messages, customer))
        .bodyJson()
        .extractingPath("$.conversation.state")
        .isEqualTo("ACTIVE");
    setBookingStatus(booking, "COMPLETED", 0);
    assertThat(get(messages, customer))
        .bodyJson()
        .extractingPath("$.conversation.state")
        .isEqualTo("GRACE");
    int message =
        json(
            sendChat(customer, id, quotation, UUID.randomUUID(), "Ảnh công việc", png("image")),
            "$.id");
    String image = messages + "/" + message + "/image";
    String key =
        jdbc.queryForObject(
            "SELECT storage_key FROM chat_messages WHERE id = ?", String.class, message);
    var file = java.nio.file.Path.of("target/test-storage", key);
    assertThat(file).exists();
    assertThat(get(image, worker)).hasStatusOk();
    assertThat(get(image, outsider)).hasStatus(HttpStatus.NOT_FOUND);

    setBookingStatus(booking, "COMPLETED", 2);
    assertThat(get(messages, worker))
        .bodyJson()
        .extractingPath("$.conversation.state")
        .isEqualTo("READ_ONLY");
    assertThat(sendChat(worker, id, quotation, UUID.randomUUID(), "Tin đã đóng", null))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(get(image, worker)).hasStatusOk();

    setBookingStatus(booking, "COMPLETED", 32);
    assertThat(get(messages, worker)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(image, worker)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get("/api/v1/chat/conversations", worker))
        .bodyJson()
        .extractingPath("$.items.length()")
        .isEqualTo(0);
    assertThat(get("/api/v1/notifications", worker))
        .bodyJson()
        .extractingPath("$.items[0].destination")
        .isEqualTo("/worker/bookings/" + booking);
    cleanup.cleanup();
    assertThat(file).exists();

    var orphan = file.resolveSibling(UUID.randomUUID() + ".png");
    java.nio.file.Files.copy(file, orphan);
    java.nio.file.Files.setLastModifiedTime(
        orphan,
        java.nio.file.attribute.FileTime.from(
            java.time.Instant.now().minus(java.time.Duration.ofDays(2))));
    setBookingStatus(booking, "COMPLETED", 92);
    cleanup.cleanup();
    cleanup.cleanup();
    assertThat(file).doesNotExist();
    assertThat(orphan).doesNotExist();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM chat_messages WHERE id = ?", Integer.class, message))
        .isZero();
    assertThat(get(WORKER_BOOKINGS + "/" + booking, worker)).hasStatusOk();
    assertThat(get(QUOTATIONS + "/" + quotation, worker)).hasStatusOk();
    assertThat(get(REQUESTS + "/" + request, customer)).hasStatusOk();
  }

  @Test
  void disputeKeepsEvidenceUntilAnAuthorizedAdminRecordsTheResolution() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    long request = publish(customer);
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    int id = conversationId(customer);
    assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "Bằng chứng", png("image")))
        .hasStatusOk();
    assertThat(accept(customer, request, quotation, 1)).hasStatusOk();
    int booking = bookingId(request);
    depart(worker, booking);
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/dispute", worker, reason())).hasStatusOk();
    setBookingStatus(booking, "DISPUTED", 100);
    cleanup.cleanup();
    assertThat(get(chatMessages(id), customer)).hasStatus(HttpStatus.NOT_FOUND);
    String dispute = "/api/v1/admin/chat/disputes/" + booking;
    assertThat(get(dispute + "/messages", customer)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get("/api/v1/admin/chat/disputes", admin))
        .bodyJson()
        .extractingPath("$.items[0].bookingId")
        .isEqualTo(booking);
    var evidence = get(dispute + "/messages", admin);
    assertThat(evidence)
        .bodyJson()
        .extractingPath("$.messages.items[0].body")
        .isEqualTo("Bằng chứng");
    int message = json(evidence, "$.messages.items[0].id");
    assertThat(get(dispute + "/messages/" + message + "/image", admin)).hasStatusOk();
    assertThat(put(dispute + "/resolution", admin, "{\"note\":\"Đã ghi nhận kết quả xử lý.\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    // The worker's dispute opened a dispute case: its evidence stays on hold while it is active.
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM dispute_cases WHERE booking_id = ? AND status = 'OPEN'",
                Integer.class,
                booking))
        .isOne();
    assertThat(get(dispute + "/messages", admin)).hasStatusOk();
    jdbc.update("UPDATE dispute_cases SET status = 'CLOSED' WHERE booking_id = ?", booking);
    assertThat(get(dispute + "/messages", admin)).hasStatus(HttpStatus.NOT_FOUND);
    cleanup.cleanup();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM chat_messages WHERE conversation_id = ?", Integer.class, id))
        .isZero();
    assertThat(
            jdbc.queryForList(
                "SELECT operation FROM chat_dispute_access ORDER BY id", String.class))
        .containsExactly("HISTORY", "IMAGE", "RESOLVE", "HISTORY");
    assertThat(get(WORKER_BOOKINGS + "/" + booking, worker)).hasStatusOk();
  }

  @Test
  void withdrawingAndResubmittingKeepsTheThreadButDoesNotReviveArchivedMessages() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    String competitor = approvedWorker("another@example.com", "0912345679");
    long request = publish(customer);
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    int id = conversationId(worker);
    assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "Lịch sử cũ", null))
        .hasStatusOk();
    assertThat(post(QUOTATIONS + "/" + quotation + "/withdraw", worker, null)).hasStatusOk();
    assertThat(get(chatMessages(id), customer))
        .bodyJson()
        .extractingPath("$.conversation.reason")
        .isEqualTo("WITHDRAWN");
    assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "Không gửi được", null))
        .hasStatus(HttpStatus.CONFLICT);
    jdbc.update(
        "UPDATE quotations SET closed_at = TIMESTAMPADD(DAY,-40,UTC_TIMESTAMP(6)) WHERE id = ?",
        quotation);
    int resubmitted = quote(worker, request, 300_000, future(3), "09:00", 90);
    assertThat(resubmitted).isNotEqualTo(quotation);
    assertThat(conversationId(worker)).isEqualTo(id);
    assertThat(get(chatMessages(id), customer))
        .bodyJson()
        .extractingPath("$.messages.items.length()")
        .isEqualTo(0);
    assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "Phiên cũ", null))
        .hasStatus(HttpStatus.CONFLICT);
    int other = quote(competitor, request, 320_000, future(3), "09:00", 90);
    assertThat(accept(customer, request, other, 1)).hasStatusOk();
    assertThat(get(chatMessages(id), worker))
        .bodyJson()
        .extractingPath("$.conversation.reason")
        .isEqualTo("ANOTHER_ACCEPTED");
  }

  @Test
  void explicitRejectionClosesChatAndNotifiesTheWorker() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    long request = publish(customer);
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    int id = conversationId(customer);
    assertThat(
            post(
                REQUESTS + "/" + request + "/quotations/" + quotation + "/reject",
                customer,
                "{\"revision\":1}"))
        .hasStatusOk();
    assertThat(get(chatMessages(id), worker))
        .bodyJson()
        .extractingPath("$.conversation.reason")
        .isEqualTo("CUSTOMER_REJECTED");
    assertThat(sendChat(worker, id, quotation, UUID.randomUUID(), "Tin nhắn đã đóng", null))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(get("/api/v1/notifications", worker))
        .bodyJson()
        .extractingPath("$.items[0].title")
        .isEqualTo("Khách hàng đã từ chối báo giá");
  }

  @Test
  void messageHistoryUsesCursorAndEnforcesSenderRate() {
    String customer = customer("owner@example.com", "0902345678");
    String worker = approvedWorker("tho@example.com", "0912345678");
    long request = publish(customer);
    int quotation = quote(worker, request, 300_000, future(3), "09:00", 90);
    int id = conversationId(customer);
    var invalid = new MockMultipartFile("image", "sai.png", "image/png", new byte[] {1, 2, 3});
    assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "", invalid))
        .hasStatus(HttpStatus.BAD_REQUEST);
    for (int i = 0; i < 25; i++) {
      assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "Khách " + i, null))
          .hasStatusOk();
      assertThat(sendChat(worker, id, quotation, UUID.randomUUID(), "Thợ " + i, null))
          .hasStatusOk();
    }
    assertThat(sendChat(customer, id, quotation, UUID.randomUUID(), "Quá giới hạn", null))
        .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    var first = get(chatMessages(id), customer);
    assertThat(first).bodyJson().extractingPath("$.messages.items.length()").isEqualTo(40);
    int cursor = json(first, "$.messages.next");
    var second = get(chatMessages(id) + "?before=" + cursor, customer);
    assertThat(second).bodyJson().extractingPath("$.messages.items.length()").isEqualTo(10);
    assertThat(second).bodyJson().extractingPath("$.messages.next").isNull();
  }

  @Test
  void expiredTokenCannotOpenAStompSession() throws Exception {
    customer("owner@example.com", "0902345678");
    long id =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'owner@example.com'", Long.class);
    var earlier =
        java.time.Clock.offset(
            java.time.Clock.systemUTC(),
            java.time.Duration.ofSeconds(-jwtProperties.accessTokenExpirationSeconds() - 5));
    var expired =
        new JwtService(jwtProperties, earlier).issueAccessToken(id, Role.CUSTOMER).token();
    try (var peer = new StompPeer(expired, false)) {
      assertThat(peer.awaitFrame("CLOSED:1008")).isEqualTo("CLOSED:1008");
    }
  }

  private int conversationId(String token) {
    var result = get("/api/v1/chat/conversations", token);
    assertThat(result).hasStatusOk();
    return json(result, "$.items[0].id");
  }

  private static String chatMessages(int conversation) {
    return "/api/v1/chat/conversations/" + conversation + "/messages";
  }

  private MvcTestResult sendChat(
      String token,
      int conversation,
      int quotation,
      UUID clientId,
      String message,
      MockMultipartFile image) {
    var builder =
        post(chatMessages(conversation))
            .multipart()
            .param("quotationId", String.valueOf(quotation))
            .param("clientId", clientId.toString())
            .param("body", message)
            .header(HttpHeaders.AUTHORIZATION, bearer(token));
    if (image != null) builder.file(image);
    return builder.exchange();
  }

  private void setBookingStatus(int id, String status, int daysAgo) {
    jdbc.update(
        """
        UPDATE bookings SET status = ?, closed_at = TIMESTAMPADD(DAY, ?, UTC_TIMESTAMP(6))
        WHERE id = ?
        """,
        status,
        -daysAgo,
        id);
  }

  private static String payload(String frame) {
    return frame.substring(frame.indexOf("\n\n") + 2).replace("\0", "");
  }

  private final class StompPeer implements AutoCloseable, java.net.http.WebSocket.Listener {
    private final java.net.http.WebSocket socket;
    private final java.util.concurrent.BlockingQueue<String> inbox =
        new java.util.concurrent.LinkedBlockingQueue<>();
    private final StringBuilder data = new StringBuilder();
    private final java.net.http.HttpClient http = java.net.http.HttpClient.newHttpClient();

    StompPeer(String token) throws Exception {
      this(token, true);
    }

    StompPeer(String token, boolean subscribe) throws Exception {
      socket =
          http.newWebSocketBuilder()
              .subprotocols("v12.stomp")
              .header("Origin", TRUSTED_ORIGIN)
              .buildAsync(java.net.URI.create("ws://localhost:" + port + "/api/v1/realtime"), this)
              .get(5, java.util.concurrent.TimeUnit.SECONDS);
      frame("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer " + token + "\n\n");
      if (!subscribe) return;
      awaitFrame("CONNECTED");
      frame("SUBSCRIBE\nid:chat-acks\ndestination:/user/queue/chat-acks\n\n");
      frame("SUBSCRIBE\nid:changes\ndestination:/user/queue/changes\n\n");
      frame("SUBSCRIBE\nid:ready\ndestination:/app/ready\n\n");
      awaitFrame("subscription:ready");
    }

    @Override
    public java.util.concurrent.CompletionStage<?> onText(
        java.net.http.WebSocket ws, CharSequence text, boolean last) {
      data.append(text);
      if (last) {
        inbox.add(data.toString().stripLeading());
        data.setLength(0);
      }
      ws.request(1);
      return null;
    }

    @Override
    public java.util.concurrent.CompletionStage<?> onClose(
        java.net.http.WebSocket ws, int statusCode, String reason) {
      inbox.add("CLOSED:" + statusCode);
      return null;
    }

    void frame(String content) {
      socket.sendText(content + "\0", true).join();
    }

    void send(int conversation, int quotation, UUID key, String body) {
      frame(
          "SEND\ndestination:/app/chat.send\ncontent-type:application/json\n\n"
              + "{\"conversationId\":%d,\"quotationId\":%d,\"clientId\":\"%s\",\"body\":\"%s\"}"
                  .formatted(conversation, quotation, key, body));
    }

    String awaitFrame(String text) throws InterruptedException {
      var deferred = new ArrayList<String>();
      long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
      try {
        while (System.nanoTime() < deadline) {
          String frame =
              inbox.poll(
                  Math.max(0, deadline - System.nanoTime()),
                  java.util.concurrent.TimeUnit.NANOSECONDS);
          if (frame == null) break;
          if (frame.contains(text)) return frame;
          deferred.add(frame);
        }
        throw new AssertionError("No STOMP frame containing " + text + "; received " + deferred);
      } finally {
        inbox.addAll(deferred);
      }
    }

    @Override
    public void close() {
      socket.abort();
      http.close();
    }
  }

  private int book(String customer, String worker, long request, String date, String time)
      throws Exception {
    int quotation = quote(worker, request, 300_000, date, time, 90);
    assertThat(accept(customer, request, quotation, 1)).hasStatusOk();
    return bookingId(request);
  }

  private void depart(String worker, int booking) {
    moveToPast(booking);
    assertThat(post(WORKER_BOOKINGS + "/" + booking + "/depart", worker, null)).hasStatusOk();
    String url = WORKER_BOOKINGS + "/" + booking + "/arrive";
    var checked = post(url, worker, null);
    assertThat(checked).hasStatusOk();
    assertThat(checked).bodyJson().doesNotHavePath("$.arrivalCode");
    assertThat(post(url, worker, "{\"code\":\"000000\"}")).hasStatus(HttpStatus.CONFLICT);
    assertThat(
            jdbc.queryForObject(
                "SELECT code_failures FROM bookings WHERE id=?", Integer.class, booking))
        .isEqualTo(1);
    String code =
        jdbc.queryForObject("SELECT arrival_code FROM bookings WHERE id=?", String.class, booking);
    assertThat(post(url, worker, "{\"code\":\"" + code + "\"}")).hasStatusOk();
  }

  /** Moves the appointment two hours into the past (no clock control in integration tests). */
  private void moveToPast(int booking) {
    jdbc.update(
        """
        UPDATE bookings SET starts_at = UTC_TIMESTAMP(6) - INTERVAL 2 HOUR,
                            ends_at = UTC_TIMESTAMP(6) - INTERVAL 30 MINUTE
        WHERE id = ?
        """,
        booking);
  }

  private int bookingId(long request) {
    return jdbc.queryForObject(
        "SELECT id FROM bookings WHERE service_request_id = ? ORDER BY id DESC LIMIT 1",
        Integer.class,
        request);
  }

  private String status(long request) {
    return jdbc.queryForObject(
        "SELECT status FROM service_requests WHERE id = ?", String.class, request);
  }

  private MvcTestResult withEvidence(String uri, String worker, String data) {
    var req =
        multipart(HttpMethod.POST, uri)
            .file(
                new MockMultipartFile(
                    "data",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    data.getBytes(StandardCharsets.UTF_8)))
            .file(png("evidence"));
    req.header(HttpHeaders.AUTHORIZATION, bearer(worker));
    return mvc.perform(req);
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

  private static MockMultipartFile renamed(MockMultipartFile file, String part)
      throws RuntimeException {
    try {
      return new MockMultipartFile(
          part, file.getOriginalFilename(), file.getContentType(), file.getBytes());
    } catch (java.io.IOException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static String reason() {
    return "{\"reason\":\"Không liên lạc được với bên kia.\"}";
  }

  private static String reschedule(String date, String time) {
    return "{\"date\":\"%s\",\"time\":\"%s\",\"reason\":\"Có việc đột xuất.\"}"
        .formatted(date, time);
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
      // The address book refuses duplicates; reuse the existing address.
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

  private int quote(
      String worker, long request, long labor, String date, String time, int minutes) {
    var result =
        post(JOBS + "/" + request + "/quotations", worker, quotation(labor, date, time, minutes));
    assertThat(result).hasStatus(HttpStatus.CREATED);
    return json(result, "$.id");
  }

  private MvcTestResult accept(String token, long request, int quotation, int revision) {
    return post(
        REQUESTS + "/" + request + "/quotations/" + quotation + "/accept",
        token,
        "{\"revision\":" + revision + "}");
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

  private static String quotation(long labor, String date, String time, int minutes) {
    return """
    {"laborCost":%d,"materialCost":120000,"inspectionFee":50000,
     "approach":"Thay ron cao su và siết lại đầu nối, kiểm tra rò rỉ sau khi lắp.",
     "appointmentDate":"%s","appointmentTime":"%s","estimatedDurationMinutes":%d,
     "notes":"Mang sẵn vật tư thay thế."}
    """
        .formatted(labor, date, time, minutes);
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
