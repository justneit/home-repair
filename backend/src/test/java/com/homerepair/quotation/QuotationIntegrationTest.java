package com.homerepair.quotation;

import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.quotation.service.CustomerQuotationService;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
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
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class QuotationIntegrationTest extends AbstractIntegrationTest {
  private static final String REQUESTS = "/api/v1/customer/service-requests";
  private static final String JOBS = "/api/v1/worker/jobs";
  private static final String QUOTATIONS = "/api/v1/worker/quotations";
  private static final String MANAGE = "/api/v1/worker/profile/manage";
  private static final String HANOI = "01";
  private static final String BA_DINH = "00004";
  private static final String NGOC_HA = "00008";

  @Autowired private UserService users;
  @Autowired private CustomerQuotationService customerQuotations;

  private String admin;
  private long plumbing;
  private long electrical;

  @BeforeEach
  void setUp() {
    users.createUser("Kiểm duyệt", "admin@example.com", "0900000010", PASSWORD, Role.ADMIN);
    admin = accessToken(login("admin@example.com", PASSWORD));
    plumbing = category("Sửa chữa đường nước");
    electrical = category("Điện dân dụng");
  }

  @Test
  void usesOnlyVisibleReviewsAndKeepsRankingIndependentOfPrice() throws Exception {
    String firstCustomer = customer("first@example.com", "0902345678");
    long booked = publish(firstCustomer, plumbing, address(firstCustomer, BA_DINH));
    String novice = approvedWorker("novice@example.com", "0912345671", plumbing, BA_DINH);
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    int quote = json(post(JOBS + "/" + booked + "/quotations", worker, quotation(300000)), "$.id");
    assertThat(accept(firstCustomer, booked, quote, 1)).hasStatusOk();
    jdbc.update("UPDATE bookings SET status='COMPLETED' WHERE quotation_id=?", quote);
    jdbc.update(
        "INSERT INTO booking_reviews(booking_id,rating,feedback,tags,created_at) SELECT id,5,'Tay nghề tốt','WORKMANSHIP',UTC_TIMESTAMP() FROM bookings WHERE quotation_id=?",
        quote);
    String customer = customer("second@example.com", "0902345679");
    long id = publish(customer, plumbing, address(customer, BA_DINH));
    String url = REQUESTS + "/" + id + "/quotations?sort=";
    int cheap = json(post(JOBS + "/" + id + "/quotations", novice, quotation(200000)), "$.id");
    int skilled = json(post(JOBS + "/" + id + "/quotations", worker, quotation(400000)), "$.id");
    for (String sort : List.of("EXPERIENCE", "RATING", "RECOMMENDED")) {
      var result = get(url + sort, customer);
      assertThat(result).bodyJson().extractingPath("$[0].id").isEqualTo(skilled);
      assertThat(result).bodyJson().extractingPath("$[0].match.reviews").isEqualTo(1);
      assertThat(result).bodyJson().extractingPath("$[0].match.factors.skill").isEqualTo(93.33);
    }
    var price = get(url + "PRICE", customer);
    assertThat(price).bodyJson().extractingPath("$[0].id").isEqualTo(cheap);
    assertThat(price).bodyJson().extractingPath("$[1].recommended").isEqualTo(true);
    jdbc.update("UPDATE booking_reviews SET hidden=1");
    var hidden = get(url + "EXPERIENCE", customer);
    assertThat(hidden).bodyJson().extractingPath("$[0].match.reviews").isEqualTo(0);
    assertThat(hidden).bodyJson().extractingPath("$[0].match.factors.skill").isEqualTo(90.0);
    assertThat(accept(customer, id, cheap, 1)).hasStatusOk();
    assertThat(get("/api/v1/admin/matching", admin))
        .bodyJson()
        .extractingPath("$.chosen")
        .isEqualTo(0);
  }

  @Test
  void scheduleAndWalletAreHardGatesBeforeScoring() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    int address = address(customer, BA_DINH);
    long booked = publish(customer, plumbing, address);
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    int quote = json(post(JOBS + "/" + booked + "/quotations", worker, quotation(300000)), "$.id");
    assertThat(accept(customer, booked, quote, 1)).hasStatusOk();
    customer = customer("second@example.com", "0902345679");
    long id = publish(customer, plumbing, address(customer, BA_DINH));
    String url = REQUESTS + "/" + id + "/recommendations";
    jdbc.update(
        "UPDATE service_requests SET schedule_type='SPECIFIC',preferred_date=?,preferred_time=(SELECT appointment_time FROM bookings LIMIT 1) WHERE id=?",
        future(3),
        id);
    assertThat(get(url, customer)).bodyJson().extractingPath("$.length()").isEqualTo(0);
    assertThat(get(JOBS, worker)).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
    jdbc.update(
        "UPDATE service_requests SET preferred_time=ADDTIME(preferred_time,'01:45:00') WHERE id=?",
        id);
    assertThat(get(url, customer)).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(get(JOBS + "?size=1", worker))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(1);
    jdbc.update("UPDATE worker_wallets SET status='FROZEN'");
    assertThat(get(url, customer)).bodyJson().extractingPath("$.length()").isEqualTo(0);
    assertThat(get(JOBS, worker)).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
  }

  @Test
  void recommendationsRespectPrivacyLiveEligibilityAndPolicy() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long id = publish(customer, plumbing, address(customer, BA_DINH));
    String url = REQUESTS + "/" + id + "/recommendations";
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    String settings = "/api/v1/admin/matching";
    String origin = "/api/v1/worker/matching-origin";
    assertThat(get(settings, customer)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get(url, worker)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get(url, customer("other@example.com", "0902345679")))
        .hasStatus(HttpStatus.NOT_FOUND);
    var initial = get(url, customer);
    assertThat(initial).bodyJson().extractingPath("$[0].score").isEqualTo(76.36);
    assertThat(initial).bodyJson().extractingPath("$[0].reviews").isEqualTo(0);
    assertThat(put(origin, worker, "{\"latitude\":91,\"longitude\":105}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(put(origin, worker, "{\"latitude\":21,\"longitude\":105}")).hasStatusOk();
    jdbc.update("UPDATE service_requests SET latitude=21.01,longitude=105 WHERE id=?", id);
    var located = get(url, customer);
    assertThat(located).bodyJson().extractingPath("$[0].distanceKm").isEqualTo(1);
    assertThat(located.getResponse().getContentAsString())
        .doesNotContain("latitude", "longitude", "streetAddress", "wallet");
    String body =
        """
        {"version":1,"reason":"Điều chỉnh thử nghiệm","settings":{"skill":30,"distance":25,"reputation":20,"availability":15,"experience":10,"topN":1,"minimum":99,"radiusKm":30,"experienceJobs":20,"maxJobs":0}}
        """;
    assertThat(put(settings, admin, body.replace("30", "31"))).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(put(settings, admin, body)).hasStatusOk();
    assertThat(put(settings, admin, body)).hasStatus(HttpStatus.CONFLICT);
    assertThat(get(url, customer)).bodyJson().extractingPath("$.length()").isEqualTo(0);
    assertThat(get(settings, admin))
        .bodyJson()
        .extractingPath("$.versions[0].version")
        .isEqualTo(2);
  }

  @Test
  void matchesOpenRequestsByCategoryAreaAndAvailabilityWithoutExposingPrivateData()
      throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long match = publish(customer, plumbing, address(customer, BA_DINH), photo(), mp4());
    long otherWard = publish(customer, plumbing, address(customer, NGOC_HA));
    long otherCategory = publish(customer, electrical, address(customer, BA_DINH));

    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    var list = get(JOBS, worker);
    assertThat(list).hasStatusOk();
    assertThat(list).bodyJson().extractingPath("$.items[*].id").isEqualTo(List.of((int) match));
    assertThat(list).bodyJson().extractingPath("$.items[0].photoCount").isEqualTo(1);
    assertThat(list).bodyJson().extractingPath("$.items[0].videoCount").isEqualTo(1);
    assertThat(list).bodyJson().extractingPath("$.items[0].wardName").isEqualTo("Phường Ba Đình");

    var detail = get(JOBS + "/" + match, worker);
    assertThat(detail).hasStatusOk();
    String body = detail.getResponse().getContentAsString(StandardCharsets.UTF_8);
    assertThat(body)
        .doesNotContain("0902345678", "10 Pho Hue", "Cong ben", "Nguyen Van A", "leak.png")
        .doesNotContain("contactPhone", "streetAddress");
    assertThat(detail).bodyJson().extractingPath("$.canQuote").isEqualTo(true);
    assertThat(detail).bodyJson().extractingPath("$.attachments.length()").isEqualTo(1);
    assertThat(detail).bodyJson().extractingPath("$.hiddenVideoCount").isEqualTo(1);
    assertThat(detail).bodyJson().doesNotHavePath("$.customerContact.contactPhone");
    int photo = json(detail, "$.attachments[0].id");
    var file = get(JOBS + "/" + match + "/attachments/" + photo, worker);
    assertThat(file).hasStatusOk();
    assertThat(file.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
        .doesNotContain("leak");
    int video =
        jdbc.queryForObject(
            "SELECT id FROM service_request_attachments WHERE media_type = 'VIDEO'", Integer.class);
    assertThat(get(JOBS + "/" + match + "/attachments/" + video, worker))
        .hasStatus(HttpStatus.NOT_FOUND);

    // Requests outside the worker's ward or categories are invisible.
    assertThat(get(JOBS + "/" + otherWard, worker)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(JOBS + "/" + otherCategory, worker)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(JOBS + "/" + otherWard + "/quotations", worker, quotation(300_000)))
        .hasStatus(HttpStatus.NOT_FOUND);

    // A province-wide area covers every ward of the province.
    assertThat(put(MANAGE + "/service-areas", worker, "{\"areas\":[{\"provinceCode\":\"01\"}]}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get(JOBS + "?sort=NEWEST", worker))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(2);
    assertThat(get(JOBS + "?q=khong co gi", worker))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(0);
    assertThat(get(JOBS + "?categoryId=" + electrical, worker))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(0);

    // Unavailable workers receive no jobs and cannot quote, but are told why.
    assertThat(put(MANAGE + "/availability", worker, "{\"availability\":\"UNAVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get(JOBS, worker)).bodyJson().extractingPath("$.totalElements").isEqualTo(0);
    assertThat(get(JOBS + "/eligibility", worker))
        .bodyJson()
        .extractingPath("$.issues")
        .isEqualTo(List.of("UNAVAILABLE"));
    assertThat(get(JOBS + "/" + match, worker)).hasStatus(HttpStatus.NOT_FOUND);

    // Cancelled requests disappear from discovery.
    assertThat(put(MANAGE + "/availability", worker, "{\"availability\":\"AVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    cancel(customer, otherWard);
    assertThat(get(JOBS, worker))
        .bodyJson()
        .extractingPath("$.items[*].id")
        .isEqualTo(List.of((int) match));
  }

  @Test
  void submitsEditsWithdrawsAndBlocksRequestChangesWhileQuotationsAreActive() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    int address = address(customer, BA_DINH);
    long request = publish(customer, plumbing, address);
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);

    var invalid =
        post(
            JOBS + "/" + request + "/quotations",
            worker,
            quotation(300_000).replace(future(3), LocalDate.now().minusDays(1).toString()));
    assertThat(invalid).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(invalid).bodyJson().hasPath("$.fieldErrors.appointmentDate");
    assertThat(post(JOBS + "/" + request + "/quotations", worker, quotation(5_000)))
        .bodyJson()
        .hasPath("$.fieldErrors.laborCost");

    var created = post(JOBS + "/" + request + "/quotations", worker, quotation(350_000));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    int id = json(created, "$.id");
    assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("SUBMITTED");
    assertThat(created).bodyJson().extractingPath("$.price.estimatedTotal").isEqualTo(470_000);
    // 10% commission on labor only, materials excluded.
    assertThat(created)
        .bodyJson()
        .extractingPath("$.commission.commissionAmount")
        .isEqualTo(35_000);
    assertThat(created).bodyJson().extractingPath("$.commission.workerProceeds").isEqualTo(435_000);
    assertThat(created).bodyJson().extractingPath("$.price.inspectionFee").isEqualTo(50_000);
    assertThat(created).bodyJson().doesNotHavePath("$.customerContact.contactPhone");

    assertThat(post(JOBS + "/" + request + "/quotations", worker, quotation(400_000)))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("QUOTATION_ALREADY_SUBMITTED");
    var job = get(JOBS + "/" + request, worker);
    assertThat(job).bodyJson().extractingPath("$.quotationCount").isEqualTo(1);
    assertThat(job).bodyJson().extractingPath("$.myQuotation.id").isEqualTo(id);
    assertThat(job).bodyJson().extractingPath("$.canQuote").isEqualTo(false);
    assertThat(get(JOBS + "?quoted=NOT_QUOTED", worker))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(0);

    // The customer cannot materially change the request any more, but can still cancel it.
    var owned = get(REQUESTS + "/" + request, customer);
    assertThat(owned).bodyJson().extractingPath("$.editable").isEqualTo(false);
    assertThat(owned).bodyJson().extractingPath("$.cancellable").isEqualTo(true);
    assertThat(owned).bodyJson().extractingPath("$.activeQuotationCount").isEqualTo(1);
    assertThat(editRequest(customer, request))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("SERVICE_REQUEST_HAS_ACTIVE_QUOTATIONS");

    var edited = put(QUOTATIONS + "/" + id, worker, quotation(400_000));
    assertThat(edited).hasStatusOk();
    assertThat(edited).bodyJson().extractingPath("$.revision").isEqualTo(2);
    assertThat(edited)
        .bodyJson()
        .extractingPath("$.events[*].action")
        .isEqualTo(List.of("SUBMITTED", "UPDATED"));
    assertThat(edited).bodyJson().extractingPath("$.events[0].price.laborCost").isEqualTo(350_000);

    var withdrawn =
        post(QUOTATIONS + "/" + id + "/withdraw", worker, "{\"reason\":\"Lịch đã kín\"}");
    assertThat(withdrawn).hasStatusOk();
    assertThat(withdrawn).bodyJson().extractingPath("$.status").isEqualTo("WITHDRAWN");
    assertThat(post(QUOTATIONS + "/" + id + "/withdraw", worker, null))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(put(QUOTATIONS + "/" + id, worker, quotation(410_000)))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("QUOTATION_STATUS_CONFLICT");
    assertThat(get(REQUESTS + "/" + request, customer))
        .bodyJson()
        .extractingPath("$.editable")
        .isEqualTo(true);
    assertThat(get(REQUESTS + "/" + request + "/quotations", customer))
        .bodyJson()
        .extractingPath("$.length()")
        .isEqualTo(0);

    // A new quotation may be sent after withdrawing; history is preserved.
    assertThat(post(JOBS + "/" + request + "/quotations", worker, quotation(380_000)))
        .hasStatus(HttpStatus.CREATED);
    assertThat(get(QUOTATIONS, worker)).bodyJson().extractingPath("$.totalElements").isEqualTo(2);
    assertThat(get(QUOTATIONS + "?status=WITHDRAWN", worker))
        .bodyJson()
        .extractingPath("$.items[*].id")
        .isEqualTo(List.of(id));
  }

  @Test
  void acceptsOneQuotationAtomicallyAndClosesCompetitors() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer, plumbing, address(customer, BA_DINH));
    String first = approvedWorker("tho1@example.com", "0912345671", plumbing, BA_DINH);
    String second = approvedWorker("tho2@example.com", "0912345672", plumbing, BA_DINH);
    String late = approvedWorker("tho3@example.com", "0912345673", plumbing, BA_DINH);
    int cheap = json(post(JOBS + "/" + request + "/quotations", first, quotation(300_000)), "$.id");
    int pricey =
        json(post(JOBS + "/" + request + "/quotations", second, quotation(500_000)), "$.id");

    var received = get(REQUESTS + "/" + request + "/quotations?sort=PRICE", customer);
    assertThat(received).bodyJson().extractingPath("$[0].recommended").isEqualTo(true);
    assertThat(received).bodyJson().extractingPath("$[1].recommended").isEqualTo(false);
    assertThat(received).hasStatusOk();
    assertThat(received).bodyJson().extractingPath("$[*].id").isEqualTo(List.of(cheap, pricey));
    assertThat(received).bodyJson().extractingPath("$[0].acceptable").isEqualTo(true);
    assertThat(received)
        .bodyJson()
        .extractingPath("$[0].worker.displayName")
        .isEqualTo("Tran Van Tho");
    assertThat(received).bodyJson().extractingPath("$[0].worker.yearsOfExperience").isEqualTo(5);
    assertThat(received).bodyJson().doesNotHavePath("$[0].commission");
    assertThat(get(REQUESTS + "/" + request + "/quotations?sort=NEWEST", customer))
        .bodyJson()
        .extractingPath("$[*].id")
        .isEqualTo(List.of(pricey, cheap));

    // The customer must accept the revision they reviewed.
    assertThat(put(QUOTATIONS + "/" + cheap, first, quotation(320_000))).hasStatusOk();
    assertThat(accept(customer, request, cheap, 1))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("QUOTATION_CHANGED");

    // Other customers cannot see or accept the quotations.
    String other = customer("other@example.com", "0902345679");
    assertThat(get(REQUESTS + "/" + request + "/quotations", other))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(accept(other, request, cheap, 2)).hasStatus(HttpStatus.NOT_FOUND);

    var accepted = accept(customer, request, cheap, 2);
    assertThat(accepted).hasStatusOk();
    assertThat(accepted).bodyJson().extractingPath("$.status").isEqualTo("ACCEPTED");
    assertThat(accepted).bodyJson().extractingPath("$.price.laborCost").isEqualTo(320_000);

    var assigned = get(REQUESTS + "/" + request, customer);
    assertThat(assigned).bodyJson().extractingPath("$.status").isEqualTo("ASSIGNED");
    assertThat(assigned).bodyJson().extractingPath("$.acceptedQuotationId").isEqualTo(cheap);
    assertThat(assigned).bodyJson().extractingPath("$.activeQuotationCount").isEqualTo(0);
    assertThat(assigned).bodyJson().extractingPath("$.cancellable").isEqualTo(false);
    assertThat(assigned)
        .bodyJson()
        .extractingPath("$.events[*].action")
        .isEqualTo(List.of("CREATED", "WORKER_ASSIGNED"));
    var closed = get(QUOTATIONS + "/" + pricey, second);
    assertThat(closed).bodyJson().extractingPath("$.status").isEqualTo("CLOSED");
    assertThat(closed).bodyJson().extractingPath("$.closedReason").isEqualTo("ANOTHER_ACCEPTED");
    assertThat(closed).bodyJson().doesNotHavePath("$.customerContact.contactPhone");

    // Duplicate acceptance, further submissions and changes to the accepted quotation fail.
    assertThat(accept(customer, request, cheap, 2))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("SERVICE_REQUEST_STATUS_CONFLICT");
    assertThat(accept(customer, request, pricey, 1)).hasStatus(HttpStatus.CONFLICT);
    assertThat(post(JOBS + "/" + request + "/quotations", late, quotation(200_000)))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(put(QUOTATIONS + "/" + cheap, first, quotation(330_000)))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(post(QUOTATIONS + "/" + cheap + "/withdraw", first, null))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("QUOTATION_STATUS_CONFLICT");
    assertThat(post(REQUESTS + "/" + request + "/cancel", customer, "{\"reason\":\"Đổi ý rồi\"}"))
        .hasStatus(HttpStatus.CONFLICT);

    // Only the selected worker now sees the exact address and contact.
    var mine = get(QUOTATIONS + "/" + cheap, first);
    assertThat(mine)
        .bodyJson()
        .extractingPath("$.customerContact.contactPhone")
        .isEqualTo("0902345678");
    assertThat(mine)
        .bodyJson()
        .extractingPath("$.customerContact.streetAddress")
        .isEqualTo("10 Pho Hue");
    assertThat(get(JOBS + "/" + request, first))
        .bodyJson()
        .extractingPath("$.assignedToMe")
        .isEqualTo(true);
    var notSelected = get(JOBS + "/" + request, second);
    assertThat(notSelected).hasStatusOk();
    assertThat(notSelected).bodyJson().extractingPath("$.status").isEqualTo("ASSIGNED");
    assertThat(notSelected)
        .bodyJson()
        .extractingPath("$.quoteBlockedReason")
        .isEqualTo("REQUEST_CLOSED");
    assertThat(notSelected).bodyJson().doesNotHavePath("$.customerContact.contactPhone");
    assertThat(get(JOBS + "/" + request, late)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM quotation_events WHERE quotation_id = ? AND action = 'ACCEPTED'",
                Integer.class,
                cheap))
        .isEqualTo(1);
  }

  @Test
  void revalidatesWorkerEligibilityBeforeAcceptance() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer, plumbing, address(customer, BA_DINH));
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    int id = json(post(JOBS + "/" + request + "/quotations", worker, quotation(300_000)), "$.id");

    assertThat(put(MANAGE + "/availability", worker, "{\"availability\":\"UNAVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    // The worker keeps access to the quotation and the job while unavailable.
    assertThat(get(QUOTATIONS + "/" + id, worker)).hasStatusOk();
    assertThat(get(JOBS + "/" + request, worker)).hasStatusOk();

    var received = get(REQUESTS + "/" + request + "/quotations", customer);
    assertThat(received).bodyJson().extractingPath("$[0].acceptable").isEqualTo(false);
    assertThat(received)
        .bodyJson()
        .extractingPath("$[0].unavailableReason")
        .isEqualTo("UNAVAILABLE");
    assertThat(accept(customer, request, id, 1))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("QUOTATION_WORKER_INELIGIBLE");

    assertThat(put(MANAGE + "/availability", worker, "{\"availability\":\"AVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(put(MANAGE + "/service-areas", worker, areas(HANOI, NGOC_HA)))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(accept(customer, request, id, 1)).hasStatus(HttpStatus.CONFLICT);
    assertThat(put(MANAGE + "/service-areas", worker, areas(HANOI, BA_DINH)))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(accept(customer, request, id, 1)).hasStatusOk();
  }

  @Test
  void cancellingARequestClosesItsActiveQuotations() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer, plumbing, address(customer, BA_DINH));
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    int id = json(post(JOBS + "/" + request + "/quotations", worker, quotation(300_000)), "$.id");

    var cancelled = cancel(customer, request);
    assertThat(cancelled).bodyJson().extractingPath("$.status").isEqualTo("CANCELLED");
    assertThat(cancelled).bodyJson().extractingPath("$.activeQuotationCount").isEqualTo(0);
    var closed = get(QUOTATIONS + "/" + id, worker);
    assertThat(closed).bodyJson().extractingPath("$.status").isEqualTo("CLOSED");
    assertThat(closed).bodyJson().extractingPath("$.closedReason").isEqualTo("REQUEST_CANCELLED");
    assertThat(closed).bodyJson().extractingPath("$.editable").isEqualTo(false);
    assertThat(get(REQUESTS + "/" + request + "/quotations", customer))
        .bodyJson()
        .extractingPath("$[0].acceptable")
        .isEqualTo(false);
    assertThat(accept(customer, request, id, 1)).hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void enforcesRolesVerificationAndOwnership() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer, plumbing, address(customer, BA_DINH));
    String worker = approvedWorker("tho@example.com", "0912345678", plumbing, BA_DINH);
    String other = approvedWorker("khac@example.com", "0912345679", plumbing, BA_DINH);
    int id = json(post(JOBS + "/" + request + "/quotations", worker, quotation(300_000)), "$.id");

    assertThat(get(JOBS, null)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(get(JOBS, customer)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get(REQUESTS + "/" + request + "/quotations", worker))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertThat(get(QUOTATIONS + "/" + id, other)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(put(QUOTATIONS + "/" + id, other, quotation(1_000_000)))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(post(QUOTATIONS + "/" + id + "/withdraw", other, null))
        .hasStatus(HttpStatus.NOT_FOUND);

    // Workers who are not approved cannot discover jobs.
    String pending = registerWorker("cho@example.com", "0912345670", plumbing);
    assertThat(get(JOBS, pending))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("WORKER_VERIFICATION_REQUIRED");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM quotations", Integer.class)).isEqualTo(1);
  }

  @Test
  void concurrentAcceptancesAssignExactlyOneWorker() throws Exception {
    String customer = customer("owner@example.com", "0902345678");
    long request = publish(customer, plumbing, address(customer, BA_DINH));
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      String worker =
          approvedWorker("tho" + i + "@example.com", "091234567" + i, plumbing, BA_DINH);
      ids.add(
          ((Number)
                  json(
                      post(JOBS + "/" + request + "/quotations", worker, quotation(300_000 + i)),
                      "$.id"))
              .longValue());
    }
    long customerId =
        jdbc.queryForObject("SELECT id FROM users WHERE email = 'owner@example.com'", Long.class);
    long sessionVersion =
        jdbc.queryForObject(
            "SELECT session_version FROM users WHERE id = ?", Long.class, customerId);
    var principal = new AuthenticatedUser(customerId, Role.CUSTOMER, sessionVersion);

    int threads = ids.size() * 2;
    CyclicBarrier barrier = new CyclicBarrier(threads);
    List<Future<Object>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
      for (int i = 0; i < threads; i++) {
        long quotationId = ids.get(i % ids.size());
        futures.add(
            executor.submit(() -> {
              barrier.await();
              try {
                return customerQuotations.accept(principal, request, quotationId, 1);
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
        .allMatch(code ->
            code == ErrorCode.SERVICE_REQUEST_STATUS_CONFLICT
                || code == ErrorCode.QUOTATION_STATUS_CONFLICT);
    assertThat(jdbc.queryForList("SELECT status FROM quotations ORDER BY status", String.class))
        .containsExactly("ACCEPTED", "CLOSED", "CLOSED");
    assertThat(
            jdbc.queryForObject(
                "SELECT status FROM service_requests WHERE id = ?", String.class, request))
        .isEqualTo("ASSIGNED");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM service_request_events WHERE action = 'WORKER_ASSIGNED'",
                Integer.class))
        .isEqualTo(1);
  }

  // --- helpers ---------------------------------------------------------------------------------

  private String customer(String email, String phone) {
    assertThat(register(email, phone, "CUSTOMER")).hasStatus(HttpStatus.CREATED);
    return accessToken(login(email, PASSWORD));
  }

  private int address(String token, String ward) {
    var result =
        post(
            "/api/v1/customer/addresses",
            token,
            """
            {"label":"HOME","contactName":"Nguyen Van A","contactPhone":"0902345678",
             "provinceCode":"01","wardCode":"%s","streetAddress":"10 Pho Hue","notes":"Cong ben"}
            """
                .formatted(ward));
    assertThat(result).hasStatus(HttpStatus.CREATED);
    return json(result, "$.id");
  }

  private long publish(String token, long category, int addressId, MockMultipartFile... files) {
    String data =
        """
        {"clientRequestId":"%s","categoryId":%d,"title":"Vòi nước bị rò rỉ",
         "description":"Vòi nước bồn rửa chén bị rỉ nước liên tục cả ngày",
         "addressId":%d,"scheduleType":"FLEXIBLE","estimatedBudget":500000}
        """
            .formatted(UUID.randomUUID(), category, addressId);
    var result = submitRequest(HttpMethod.POST, REQUESTS, token, data, files);
    assertThat(result).hasStatus(HttpStatus.CREATED);
    return ((Number) json(result, "$.id")).longValue();
  }

  private MvcTestResult editRequest(String token, long request) {
    String data =
        """
        {"categoryId":%d,"title":"Vòi nước bị rò rỉ nặng",
         "description":"Vòi nước bồn rửa chén bị rỉ nước liên tục cả ngày","scheduleType":"ASAP"}
        """
            .formatted(plumbing);
    return submitRequest(HttpMethod.PUT, REQUESTS + "/" + request, token, data);
  }

  private MvcTestResult cancel(String token, long request) {
    return post(REQUESTS + "/" + request + "/cancel", token, "{\"reason\":\"Không cần nữa\"}");
  }

  private MvcTestResult accept(String token, long request, int quotation, int revision) {
    return post(
        REQUESTS + "/" + request + "/quotations/" + quotation + "/accept",
        token,
        "{\"revision\":" + revision + "}");
  }

  /** Registers a worker for one category (verification pending). */
  private String registerWorker(String email, String phone, long category) {
    var registration =
        post("/api/v1/auth/register/worker")
            .multipart()
            .file(jsonPart("data", withEmailVerification(registrationJson(email, phone, category))))
            .file(png("profilePhoto"))
            .file(png("idCardFront"))
            .file(png("idCardBack"))
            .file(jpeg("portrait"))
            .exchange();
    assertThat(registration).hasStatus(HttpStatus.CREATED);
    return accessToken(login(email, PASSWORD));
  }

  /** An approved, available worker covering one ward of Hà Nội. */
  private String approvedWorker(String email, String phone, long category, String ward) {
    String token = registerWorker(email, phone, category);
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
    assertThat(put(MANAGE + "/service-areas", token, areas(HANOI, ward)))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(put(MANAGE + "/availability", token, "{\"availability\":\"AVAILABLE\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    return token;
  }

  private static String areas(String province, String ward) {
    return "{\"areas\":[{\"provinceCode\":\"%s\",\"wardCode\":\"%s\"}]}".formatted(province, ward);
  }

  private static String quotation(long labor) {
    return """
    {"laborCost":%d,"materialCost":120000,"inspectionFee":50000,
     "approach":"Thay ron cao su và siết lại đầu nối, kiểm tra rò rỉ sau khi lắp.",
     "appointmentDate":"%s","appointmentTime":"09:00","estimatedDurationMinutes":90,
     "notes":"Mang sẵn vật tư thay thế."}
    """
        .formatted(labor, future(3));
  }

  private static String future(int days) {
    return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(days).toString();
  }

  private long category(String name) {
    return jdbc.queryForObject(
        "SELECT id FROM service_categories WHERE name = ?", Long.class, name);
  }

  private MvcTestResult get(String uri, String token) {
    var request = mvc.get().uri(uri);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return request.exchange();
  }

  private MvcTestResult put(String uri, String token, String json) {
    return mvc.put()
        .uri(uri)
        .header(HttpHeaders.AUTHORIZATION, bearer(token))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json)
        .exchange();
  }

  private MvcTestResult post(String uri, String token, String json) {
    var request = mvc.method(HttpMethod.POST).uri(uri);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
    return request.exchange();
  }

  private MvcTestResult submitRequest(
      HttpMethod method, String uri, String token, String data, MockMultipartFile... files) {
    var request =
        multipart(method, uri)
            .file(
                new MockMultipartFile(
                    "data",
                    "",
                    MediaType.APPLICATION_JSON_VALUE,
                    data.getBytes(StandardCharsets.UTF_8)));
    for (var file : files) request.file(file);
    request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return mvc.perform(request);
  }

  private static MockMultipartFile photo() throws Exception {
    var output = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB), "png", output);
    return new MockMultipartFile("attachments", "leak.png", "image/png", output.toByteArray());
  }

  private static MockMultipartFile mp4() {
    byte[] content = new byte[256];
    byte[] header = {
      0, 0, 0, 24, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0, 2, 0, 'i', 's', 'o', 'm', 'm', 'p',
      '4', '1'
    };
    System.arraycopy(header, 0, content, 0, header.length);
    return new MockMultipartFile("attachments", "clip.mp4", "video/mp4", content);
  }
}
