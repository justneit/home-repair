package com.homerepair.worker.ekyc;

import static com.homerepair.support.WorkerFixtures.applicationJson;
import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.storage.FileStorageService;
import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import com.homerepair.worker.ekyc.EkycProvider.Authenticity;
import com.homerepair.worker.ekyc.EkycProvider.Evidence;
import com.homerepair.worker.ekyc.EkycProvider.Face;
import com.homerepair.worker.ekyc.EkycProvider.IdCard;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@TestPropertySource(properties = "app.ekyc.mode=mock")
class EkycIntegrationTest extends AbstractIntegrationTest {
  private static final String ADMIN = "/api/v1/admin/worker-verifications/";
  private static final String EMAIL = "worker@example.com";
  private static final Evidence GOOD = evidence("001090000001", true);

  @Autowired private UserService users;
  @Autowired private EkycService service;
  @Autowired private EkycChecks checks;
  @Autowired private EkycProperties properties;
  @Autowired private FileStorageService storage;
  private long categoryId;
  private String adminToken;

  @BeforeEach
  void prepare() {
    categoryId =
        jdbc.queryForObject(
            "SELECT id FROM service_categories WHERE name = 'Điện dân dụng'", Long.class);
    users.createUser("Quan Tri", "admin@example.com", "0900000000", PASSWORD, Role.ADMIN);
    adminToken = accessToken(login("admin@example.com", PASSWORD));
  }

  @Test
  void requiresAFacePhoto() {
    assertThat(mvc.get().uri("/api/v1/auth/register/worker/requirements"))
        .bodyJson()
        .extractingPath("$.facePhotoRequired")
        .isEqualTo(true);

    var missing = registerWorker(EMAIL, "0912345678", null);
    assertThat(missing).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(missing)
        .bodyJson()
        .extractingPath("$.fieldErrors")
        .asMap()
        .containsOnlyKeys("facePhoto");
    assertThat(
            registerWorker(
                EMAIL,
                "0912345678",
                new MockMultipartFile("facePhoto", "face.mp4", "video/mp4", new byte[128])))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(count("users")).as("only the administrator").isEqualTo(1);
    assertThat(count("worker_ekyc_checks")).isZero();
  }

  @Test
  void ignoresAPortraitBecauseTheFacePhotoReplacesIt() {
    var registered =
        mvc.post()
            .uri("/api/v1/auth/register/worker")
            .multipart()
            .file(
                jsonPart(
                    "data",
                    withEmailVerification(registrationJson(EMAIL, "0912345678", categoryId))))
            .file(png("profilePhoto"))
            .file(png("idCardFront"))
            .file(png("idCardBack"))
            .file(jpeg("portrait"))
            .file(jpeg("facePhoto"))
            .header(HttpHeaders.ORIGIN, TRUSTED_ORIGIN)
            .exchange();
    assertThat(registered).hasStatus(HttpStatus.CREATED);
    assertThat(
            jdbc.queryForList(
                "SELECT document_type FROM worker_verification_documents", String.class))
        .containsExactlyInAnyOrder("PROFILE_PHOTO", "ID_CARD_FRONT", "ID_CARD_BACK", "FACE_PHOTO");
  }

  @Test
  void passedCheckIsShownToAdminsAndAllowsPlainApproval() {
    long id = submit(EMAIL, "0912345678");
    String worker = accessToken(login(EMAIL, PASSWORD));
    var overview = get("/api/v1/worker/verification", worker);
    assertThat(overview).bodyJson().extractingPath("$.identityCheckRunning").isEqualTo(true);

    assertThat(service.runNext()).isTrue();
    assertThat(service.runNext()).isFalse();

    var detail = get(ADMIN + id, adminToken);
    assertThat(detail).bodyJson().extractingPath("$.ekyc.outcome").isEqualTo("PASS");
    assertThat(detail).bodyJson().extractingPath("$.ekyc.simulated").isEqualTo(true);
    overview = get("/api/v1/worker/verification", worker);
    assertThat(overview).bodyJson().extractingPath("$.identityCheckRunning").isEqualTo(false);
    assertThat(overview).bodyJson().doesNotHavePath("$.ekyc");
    assertThat(adminPost(id, "approve", null)).hasStatusOk();
  }

  @Test
  void approvalWithoutAPassNeedsAnInternalReason() {
    long id = submit(EMAIL, "0912345678");
    runWith(request -> evidence("001090000001", false));

    assertThat(get(ADMIN + id, adminToken))
        .bodyJson()
        .extractingPath("$.ekyc.issues")
        .asList()
        .containsExactly("FACE_MISMATCH");
    var refused = adminPost(id, "approve", null);
    assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(refused).bodyJson().hasPath("$.fieldErrors.reason");
    assertThat(jdbc.queryForObject("SELECT verification_status FROM worker_profiles", String.class))
        .isEqualTo("PENDING");

    var approved = adminPost(id, "approve", "{\"reason\":\"Đã gặp trực tiếp\"}");
    assertThat(approved).hasStatusOk();
    assertThat(approved)
        .bodyJson()
        .extractingPath("$.history[1].reason")
        .isEqualTo("Đã gặp trực tiếp");
    String worker = accessToken(login(EMAIL, PASSWORD));
    assertThat(get("/api/v1/worker/verification", worker))
        .bodyJson()
        .doesNotHavePath("$.history[1].reason");
  }

  @Test
  void decidingEarlyCancelsTheCheck() {
    long id = submit(EMAIL, "0912345678");
    assertThat(adminPost(id, "approve", null)).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(adminPost(id, "reject", "{\"reason\":\"Ảnh bị mờ\"}")).hasStatusOk();
    assertThat(status(id)).isEqualTo("CANCELLED");
    assertThat(service.runNext()).isFalse();

    // A resubmission keeps the previous photo and is checked again.
    var resubmitted =
        mvc.post()
            .uri("/api/v1/worker/verification/applications")
            .multipart()
            .file(jsonPart("data", applicationJson("Tran Van Tho", categoryId)))
            .header(HttpHeaders.AUTHORIZATION, bearer(accessToken(login(EMAIL, PASSWORD))))
            .exchange();
    assertThat(resubmitted).hasStatusOk();
    assertThat(service.runNext()).isTrue();
    assertThat(status(currentApplication(EMAIL))).isEqualTo("COMPLETED");
  }

  @Test
  void findsAnIdentityNumberUsedByAnotherWorkerWithoutStoringIt() {
    long first = submit(EMAIL, "0912345678");
    runWith(request -> GOOD);
    long second = submit("other@example.com", "0933333333");
    runWith(request -> GOOD);

    assertThat(outcome(first)).isEqualTo("PASS");
    assertThat(outcome(second)).isEqualTo("FAIL");
    var row = jdbc.queryForMap("SELECT * FROM worker_ekyc_checks WHERE application_id = ?", second);
    assertThat(row.get("issues")).isEqualTo("ID_USED_BY_ANOTHER_WORKER");
    assertThat(row.get("id_number_last4")).isEqualTo("0001");
    assertThat(row.values()).noneMatch(value -> "001090000001".equals(String.valueOf(value)));
  }

  @Test
  void outagesAreRetriedThenLeftToTheAdministrator() {
    long id = submit(EMAIL, "0912345678");
    EkycProvider down =
        request -> {
          throw new EkycProviderException("down", true);
        };
    for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
      assertThat(status(id)).isEqualTo("QUEUED");
      var later = Clock.offset(Clock.systemUTC(), Duration.ofMinutes(10L * attempt));
      assertThat(new EkycService(properties, checks, storage, later, down).runNext()).isTrue();
    }
    assertThat(status(id)).isEqualTo("FAILED");

    assertThat(adminPost(id, "ekyc/retry", null)).hasStatusOk();
    assertThat(adminPost(id, "ekyc/retry", null)).hasStatus(HttpStatus.CONFLICT);
    runWith(request -> GOOD);
    assertThat(outcome(id)).isEqualTo("PASS");
  }

  @Test
  void stopsAtTheDailyLimitAndRecoversInterruptedChecks() {
    long id = submit(EMAIL, "0912345678");
    submit("other@example.com", "0933333333");
    var now = Clock.systemUTC().instant().plusSeconds(1);
    var interrupted = checks.claim(now, 3, 1).orElseThrow();
    assertThat(checks.claim(now, 3, 1)).as("daily limit").isEmpty();

    var later = now.plus(EkycChecks.LEASE).plusSeconds(1);
    var ids =
        java.util.Set.of(
            checks.claim(later, 3, 9).orElseThrow().id(),
            checks.claim(later, 3, 9).orElseThrow().id());
    assertThat(ids).hasSize(2).contains(interrupted.id());
    checks.complete(interrupted, java.util.List.of(), null, null, null, now);
    assertThat(status(id)).as("the interrupted attempt lost the row").isEqualTo("RUNNING");
  }

  // --- helpers -------------------------------------------------------------------------------

  private static Evidence evidence(String number, boolean match) {
    return new Evidence(
        new IdCard(number, "TRẦN VĂN THỌ", LocalDate.of(1990, 5, 20), null, true, false),
        true,
        new Authenticity(true, false, false),
        new Face(true, false, match, new BigDecimal("50")));
  }

  private void runWith(EkycProvider provider) {
    var clock = Clock.offset(Clock.systemUTC(), Duration.ofSeconds(1));
    assertThat(new EkycService(properties, checks, storage, clock, provider).runNext()).isTrue();
  }

  private long submit(String email, String phone) {
    assertThat(registerWorker(email, phone, jpeg("facePhoto"))).hasStatus(HttpStatus.CREATED);
    return currentApplication(email);
  }

  private MvcTestResult registerWorker(String email, String phone, MockMultipartFile facePhoto) {
    var request =
        mvc.post()
            .uri("/api/v1/auth/register/worker")
            .multipart()
            .file(
                jsonPart("data", withEmailVerification(registrationJson(email, phone, categoryId))))
            .file(png("profilePhoto"))
            .file(png("idCardFront"))
            .file(png("idCardBack"));
    if (facePhoto != null) request.file(facePhoto);
    return request.header(HttpHeaders.ORIGIN, TRUSTED_ORIGIN).exchange();
  }

  private MvcTestResult get(String uri, String token) {
    return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(token)).exchange();
  }

  private MvcTestResult adminPost(long id, String action, String body) {
    var request =
        mvc.post()
            .uri(ADMIN + id + "/" + action)
            .header(HttpHeaders.AUTHORIZATION, bearer(adminToken));
    if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
    return request.exchange();
  }

  private long currentApplication(String email) {
    return jdbc.queryForObject(
        "SELECT p.current_application_id FROM worker_profiles p JOIN users u ON u.id = p.user_id"
            + " WHERE u.email = ?",
        Long.class,
        email);
  }

  private String status(long id) {
    return jdbc.queryForObject(
        "SELECT status FROM worker_ekyc_checks WHERE application_id = ?", String.class, id);
  }

  private String outcome(long id) {
    return jdbc.queryForObject(
        "SELECT outcome FROM worker_ekyc_checks WHERE application_id = ?", String.class, id);
  }

  private long count(String table) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
  }
}
