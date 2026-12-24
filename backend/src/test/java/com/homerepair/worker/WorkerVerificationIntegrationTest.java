package com.homerepair.worker;

import static com.homerepair.support.WorkerFixtures.applicationJson;
import static com.homerepair.support.WorkerFixtures.fakeImage;
import static com.homerepair.support.WorkerFixtures.jpeg;
import static com.homerepair.support.WorkerFixtures.jsonPart;
import static com.homerepair.support.WorkerFixtures.pdf;
import static com.homerepair.support.WorkerFixtures.png;
import static com.homerepair.support.WorkerFixtures.registrationJson;
import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMultipartMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class WorkerVerificationIntegrationTest extends AbstractIntegrationTest {

  private static final String WORKER_EMAIL = "worker@example.com";
  private static final String WORKER_PHONE = "0912345678";
  private static final String ADMIN_PATH = "/api/v1/admin/worker-verifications";
  private static final Path STORAGE = Path.of("target/test-storage");

  @Autowired private UserService userService;
  private long electricalId;
  private long airConditionerId;

  @BeforeEach
  void loadCategories() {
    electricalId = categoryId("Điện dân dụng");
    airConditionerId = categoryId("Sửa chữa máy lạnh");
  }

  @Nested
  class Registration {

    @Test
    void createsActiveAccountWithPendingApplicationAndStoredDocuments() throws IOException {
      long filesBefore = storedFileCount();

      MvcTestResult result =
          registerWorker(registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId), true);

      assertThat(result).hasStatus(HttpStatus.CREATED);
      assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("WORKER");
      assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
      assertThat(result)
          .bodyJson()
          .extractingPath("$.workerVerificationStatus")
          .isEqualTo("PENDING");
      assertThat(
              jdbc.queryForObject(
                  "SELECT p.verification_status FROM worker_profiles p JOIN users u"
                      + " ON u.id = p.user_id WHERE u.email = ?",
                  String.class,
                  WORKER_EMAIL))
          .isEqualTo("PENDING");
      assertThat(
              jdbc.queryForList(
                  "SELECT area FROM worker_application_service_areas ORDER BY sort_order",
                  String.class))
          .as("service areas are trimmed and de-duplicated")
          .containsExactly("Quận 1", "Quận 3");
      assertThat(
              jdbc.queryForList(
                  "SELECT document_type FROM worker_verification_documents ORDER BY id",
                  String.class))
          .containsExactlyInAnyOrder(
              "PROFILE_PHOTO", "ID_CARD_FRONT", "ID_CARD_BACK", "PORTRAIT", "CERTIFICATE");
      assertThat(storedFileCount()).isEqualTo(filesBefore + 5);
      List<String> keys =
          jdbc.queryForList("SELECT storage_key FROM worker_verification_documents", String.class);
      assertThat(keys)
          .allMatch(key -> key.matches("worker-documents/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.\\w+"))
          .noneMatch(key -> key.contains("idCardFront") || key.contains(".."));
      assertThat(eventActions(WORKER_EMAIL)).containsExactly("SUBMITTED");
    }

    @Test
    void reportsEveryMissingOrInvalidFileAndCreatesNothing() throws IOException {
      long filesBefore = storedFileCount();

      MvcTestResult result =
          multipart("/api/v1/auth/register/worker")
              .file(
                  jsonPart(
                      "data",
                      withEmailVerification(
                          registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId))))
              .file(png("profilePhoto"))
              .file(fakeImage("idCardFront"))
              .file(new MockMultipartFile("portrait", "p.gif", "image/gif", "GIF89a".getBytes()))
              .exchange();

      assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(result)
          .bodyJson()
          .extractingPath("$.fieldErrors")
          .asMap()
          .containsOnlyKeys("idCardFront", "idCardBack", "portrait");
      assertNothingCreated(filesBefore);
    }

    @Test
    void enforcesMinimumAgeConsentAndActiveCategories() throws IOException {
      long filesBefore = storedFileCount();
      String tooYoung = java.time.LocalDate.now().minusYears(17).toString();

      MvcTestResult underage =
          registerWorker(
              registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId, tooYoung, true), false);
      assertThat(underage).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(underage).bodyJson().hasPath("$.fieldErrors.dateOfBirth");

      MvcTestResult noConsent =
          registerWorker(
              registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId, "1990-01-01", false),
              false);
      assertThat(noConsent).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(noConsent).bodyJson().hasPath("$.fieldErrors.identityDocumentConsent");

      jdbc.update("UPDATE service_categories SET active = FALSE WHERE id = ?", electricalId);
      MvcTestResult inactive =
          registerWorker(registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId), false);
      assertThat(inactive).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(inactive).bodyJson().hasPath("$.fieldErrors.serviceCategoryIds");

      assertNothingCreated(filesBefore);
    }

    @Test
    void duplicateEmailLeavesNoNewAccountOrFiles() throws IOException {
      register(WORKER_EMAIL, "0987654321", "CUSTOMER");
      long filesBefore = storedFileCount();

      MvcTestResult result =
          registerWorker(registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId), true);

      assertThat(result).hasStatus(HttpStatus.CONFLICT);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("EMAIL_ALREADY_EXISTS");
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(1);
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM worker_profiles", Integer.class))
          .isZero();
      assertThat(storedFileCount()).isEqualTo(filesBefore);
    }

    @Test
    void requiresTrustedOrigin() {
      MvcTestResult result =
          mvc.post()
              .uri("/api/v1/auth/register/worker")
              .multipart()
              .file(
                  jsonPart(
                      "data",
                      withEmailVerification(
                          registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId))))
              .exchange();

      assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INVALID_ORIGIN");
    }
  }

  @Nested
  class PendingWorker {

    @Test
    void canLogInButCannotUseServiceProviderFunctions() {
      String token = registerAndLogin();

      MvcTestResult me = get("/api/v1/auth/me", token);
      assertThat(me).bodyJson().extractingPath("$.workerVerificationStatus").isEqualTo("PENDING");

      MvcTestResult profile = get("/api/v1/worker/profile", token);
      assertThat(profile).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(profile)
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("WORKER_VERIFICATION_REQUIRED");

      MvcTestResult overview = get("/api/v1/worker/verification", token);
      assertThat(overview).hasStatusOk();
      assertThat(overview).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
      assertThat(overview).bodyJson().extractingPath("$.canSubmit").isEqualTo(false);
      assertThat(overview).bodyJson().doesNotHavePath("$.currentApplication.reviewedBy");
      assertThat(overview).bodyJson().doesNotHavePath("$.history[0].actor");
    }

    @Test
    void cannotSubmitAnotherApplicationWhilePending() {
      String token = registerAndLogin();

      MvcTestResult result =
          submitApplication(token, applicationJson("Tran Van Tho", electricalId));

      assertThat(result).hasStatus(HttpStatus.CONFLICT);
      assertThat(result)
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("VERIFICATION_STATUS_CONFLICT");
    }
  }

  @Nested
  class AdminReview {

    private String adminToken;

    @BeforeEach
    void createAdmin() {
      userService.createUser("Quan Tri", "admin@example.com", "0900000000", PASSWORD, Role.ADMIN);
      adminToken = accessToken(login("admin@example.com", PASSWORD));
    }

    @Test
    void listsSearchesAndFiltersCurrentApplications() {
      registerAndLogin();
      registerWorker(registrationJson("other@example.com", "0933333333", airConditionerId), false);

      assertThat(totalOf(ADMIN_PATH + "?status=PENDING")).isEqualTo(2);
      assertThat(totalOf(ADMIN_PATH + "?status=APPROVED")).isZero();
      assertThat(totalOf(ADMIN_PATH + "?q=other@exam")).isEqualTo(1);
      assertThat(totalOf(ADMIN_PATH + "?q=0912345")).isEqualTo(1);
      assertThat(totalOf(ADMIN_PATH + "?q=tran van")).as("accent-insensitive").isEqualTo(2);
      assertThat(totalOf(ADMIN_PATH + "?q=%25")).as("wildcards are literal").isZero();
      assertThat(totalOf(ADMIN_PATH + "?categoryId=" + airConditionerId)).isEqualTo(1);
      assertThat(get(ADMIN_PATH + "?status=NONSENSE", adminToken))
          .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void registrationAreasAreAvailableToGuestsAndBecomeMatchableOnApproval() {
      var catalogue = mvc.get().uri("/api/v1/service-areas").exchange();
      assertThat(catalogue).hasStatusOk();
      assertThat(catalogue)
          .bodyJson()
          .extractingPath("$[?(@.wardCode == '20341')].name")
          .asList()
          .containsExactly("Phường Tam Kỳ, Thành phố Đà Nẵng");
      String data =
          registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId)
              .replace("Quận 1", "Phường Tam Kỳ, Thành phố Đà Nẵng")
              .replace("Quận 3", "Thành phố Hà Nội");
      assertThat(registerWorker(data, false)).hasStatus(HttpStatus.CREATED);
      assertThat(adminPost(currentApplicationId(), "approve", null)).hasStatusOk();
      assertThat(
              jdbc.queryForList(
                  "SELECT CONCAT(province_code, ':', ward_code) FROM worker_service_areas",
                  String.class))
          .containsExactlyInAnyOrder("48:20341", "01:");
    }

    @Test
    void approvalTakesEffectWithoutANewAccessToken() {
      String workerToken = registerAndLogin();
      long applicationId = currentApplicationId();

      MvcTestResult detail = get(ADMIN_PATH + "/" + applicationId, adminToken);
      assertThat(detail).hasStatusOk();
      assertThat(detail).bodyJson().extractingPath("$.worker.email").isEqualTo(WORKER_EMAIL);
      assertThat(detail)
          .bodyJson()
          .extractingPath("$.allowedActions")
          .asList()
          .containsExactly("APPROVE", "REJECT");
      assertThat(detail).bodyJson().extractingPath("$.application.documents").asList().hasSize(4);

      MvcTestResult approved = adminPost(applicationId, "approve", null);
      assertThat(approved).hasStatusOk();
      assertThat(approved).bodyJson().extractingPath("$.application.status").isEqualTo("APPROVED");
      assertThat(approved)
          .bodyJson()
          .extractingPath("$.application.reviewedBy.fullName")
          .isEqualTo("Quan Tri");
      assertThat(approved).bodyJson().hasPath("$.application.reviewedAt");

      // Same access token as before the approval.
      MvcTestResult profile = get("/api/v1/worker/profile", workerToken);
      assertThat(profile).hasStatusOk();
      assertThat(profile).bodyJson().extractingPath("$.verificationStatus").isEqualTo("APPROVED");
      assertThat(get("/api/v1/auth/me", workerToken))
          .bodyJson()
          .extractingPath("$.workerVerificationStatus")
          .isEqualTo("APPROVED");
    }

    @Test
    void rejectionNeedsReasonAndWorkerCanCorrectAndResubmit() {
      String workerToken = registerAndLogin();
      long firstApplication = currentApplicationId();

      assertThat(adminPost(firstApplication, "reject", "{\"reason\":\" \"}"))
          .hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(adminPost(firstApplication, "reject", null)).hasStatus(HttpStatus.BAD_REQUEST);

      MvcTestResult rejected =
          adminPost(firstApplication, "reject", "{\"reason\":\"Ảnh CCCD mặt trước bị mờ\"}");
      assertThat(rejected).hasStatusOk();

      MvcTestResult overview = get("/api/v1/worker/verification", workerToken);
      assertThat(overview).bodyJson().extractingPath("$.status").isEqualTo("REJECTED");
      assertThat(overview).bodyJson().extractingPath("$.canSubmit").isEqualTo(true);
      assertThat(overview)
          .bodyJson()
          .extractingPath("$.currentApplication.rejectionReason")
          .isEqualTo("Ảnh CCCD mặt trước bị mờ");
      assertThat(get("/api/v1/worker/profile", workerToken)).hasStatus(HttpStatus.FORBIDDEN);

      // Correction: new front image only; the other files are kept from the first application.
      MvcTestResult resubmitted =
          multipart("/api/v1/worker/verification/applications")
              .file(jsonPart("data", applicationJson("Trần Văn Thọ", airConditionerId)))
              .file(jpeg("idCardFront"))
              .header(HttpHeaders.AUTHORIZATION, bearer(workerToken))
              .exchange();
      assertThat(resubmitted).hasStatusOk();
      assertThat(resubmitted).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
      assertThat(resubmitted)
          .bodyJson()
          .extractingPath("$.currentApplication.documents")
          .asList()
          .hasSize(4);
      assertThat(resubmitted)
          .bodyJson()
          .extractingPath("$.currentApplication.serviceCategories[0].name")
          .isEqualTo("Sửa chữa máy lạnh");
      assertThat(
              jdbc.queryForObject(
                  "SELECT full_name FROM users WHERE email = ?", String.class, WORKER_EMAIL))
          .isEqualTo("Tran Van Tho");

      long secondApplication = currentApplicationId();
      assertThat(secondApplication).isNotEqualTo(firstApplication);
      // The first application and its decision are preserved.
      assertThat(
              jdbc.queryForObject(
                  "SELECT status FROM worker_verification_applications WHERE id = ?",
                  String.class,
                  firstApplication))
          .isEqualTo("REJECTED");
      assertThat(adminPost(firstApplication, "approve", null))
          .as("old applications cannot be decided")
          .hasStatus(HttpStatus.CONFLICT);

      assertThat(adminPost(secondApplication, "approve", null)).hasStatusOk();
      assertThat(get("/api/v1/worker/profile", workerToken)).hasStatusOk();

      MvcTestResult detail = get(ADMIN_PATH + "/" + secondApplication, adminToken);
      assertThat(detail).bodyJson().extractingPath("$.applications").asList().hasSize(2);
      assertThat(eventActions(WORKER_EMAIL))
          .containsExactly("SUBMITTED", "REJECTED", "SUBMITTED", "APPROVED");
      assertThat(detail)
          .bodyJson()
          .extractingPath("$.history[1].actor.fullName")
          .isEqualTo("Quan Tri");
    }

    @Test
    void revocationRemovesAccessImmediately() {
      String workerToken = registerAndLogin();
      long applicationId = currentApplicationId();
      adminPost(applicationId, "approve", null);
      assertThat(get("/api/v1/worker/profile", workerToken)).hasStatusOk();

      assertThat(adminPost(applicationId, "revoke", "{}")).hasStatus(HttpStatus.BAD_REQUEST);
      MvcTestResult revoked =
          adminPost(applicationId, "revoke", "{\"reason\":\"Nhiều khiếu nại từ khách hàng\"}");
      assertThat(revoked).hasStatusOk();
      assertThat(revoked)
          .bodyJson()
          .extractingPath("$.application.revocationReason")
          .isEqualTo("Nhiều khiếu nại từ khách hàng");
      assertThat(revoked)
          .bodyJson()
          .extractingPath("$.worker.verificationStatus")
          .isEqualTo("REVOKED");

      MvcTestResult profile = get("/api/v1/worker/profile", workerToken);
      assertThat(profile).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(profile)
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("WORKER_VERIFICATION_REQUIRED");
      assertThat(get("/api/v1/worker/verification", workerToken))
          .bodyJson()
          .extractingPath("$.canSubmit")
          .isEqualTo(true);
    }

    @Test
    void refusesInvalidTransitions() {
      registerAndLogin();
      long applicationId = currentApplicationId();

      assertConflict(adminPost(applicationId, "revoke", "{\"reason\":\"Không hợp lệ\"}"));
      adminPost(applicationId, "approve", null);
      assertConflict(adminPost(applicationId, "approve", null));
      assertConflict(adminPost(applicationId, "reject", "{\"reason\":\"Quá muộn rồi\"}"));
      adminPost(applicationId, "revoke", "{\"reason\":\"Thu hồi thử nghiệm\"}");
      assertConflict(adminPost(applicationId, "revoke", "{\"reason\":\"Thu hồi lần hai\"}"));
      assertConflict(adminPost(applicationId, "approve", null));
      assertThat(adminPost(999_999L, "approve", null)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void reviewEndpointsRequireAdmin() {
      String workerToken = registerAndLogin();
      long applicationId = currentApplicationId();

      assertThat(get(ADMIN_PATH, workerToken)).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(
              mvc.post()
                  .uri(ADMIN_PATH + "/" + applicationId + "/approve")
                  .header(HttpHeaders.AUTHORIZATION, bearer(workerToken)))
          .hasStatus(HttpStatus.FORBIDDEN);
      assertThat(mvc.get().uri(ADMIN_PATH)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private void assertConflict(MvcTestResult result) {
      assertThat(result).hasStatus(HttpStatus.CONFLICT);
      assertThat(result)
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("VERIFICATION_STATUS_CONFLICT");
    }

    private MvcTestResult adminPost(long applicationId, String action, String body) {
      var request =
          mvc.post()
              .uri(ADMIN_PATH + "/" + applicationId + "/" + action)
              .header(HttpHeaders.AUTHORIZATION, bearer(adminToken));
      if (body != null) {
        request.contentType(MediaType.APPLICATION_JSON).content(body);
      }
      return request.exchange();
    }

    private int totalOf(String uri) {
      MvcTestResult result = get(uri, adminToken);
      assertThat(result).hasStatusOk();
      return json(result, "$.totalElements");
    }
  }

  @Nested
  class DocumentAccess {

    @Test
    void onlyOwnerAndAdminsCanReadDocuments() {
      String ownerToken = registerAndLogin();
      long documentId =
          jdbc.queryForObject(
              "SELECT id FROM worker_verification_documents WHERE document_type = 'ID_CARD_FRONT'",
              Long.class);
      String ownerPath = "/api/v1/worker/verification/documents/" + documentId;

      MvcTestResult own = get(ownerPath, ownerToken);
      assertThat(own).hasStatusOk();
      assertThat(own.getResponse().getContentType()).isEqualTo("image/png");
      assertThat(own.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
      assertThat(own.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
      assertThat(own.getResponse().getContentAsByteArray())
          .startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');

      registerWorker(registrationJson("other@example.com", "0933333333", electricalId), false);
      String otherToken = accessToken(login("other@example.com", PASSWORD));
      assertThat(get(ownerPath, otherToken))
          .as("another worker cannot even learn that the document exists")
          .hasStatus(HttpStatus.NOT_FOUND);

      register("customer@example.com", "0944444444", "CUSTOMER");
      String customerToken = accessToken(login("customer@example.com", PASSWORD));
      assertThat(get(ownerPath, customerToken)).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(mvc.get().uri(ownerPath)).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(get(ADMIN_PATH + "/documents/" + documentId, ownerToken))
          .hasStatus(HttpStatus.FORBIDDEN);

      userService.createUser("Quan Tri", "admin@example.com", "0900000000", PASSWORD, Role.ADMIN);
      String adminToken = accessToken(login("admin@example.com", PASSWORD));
      assertThat(get(ADMIN_PATH + "/documents/" + documentId, adminToken)).hasStatusOk();
      assertThat(get(ownerPath, adminToken))
          .as("admins use the admin endpoint, not the worker one")
          .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void storageIsNotPubliclyServed() {
      registerAndLogin();
      String key =
          jdbc.queryForObject(
              "SELECT storage_key FROM worker_verification_documents LIMIT 1", String.class);

      assertThat(mvc.get().uri("/" + key)).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(mvc.get().uri("/storage/" + key)).hasStatus(HttpStatus.UNAUTHORIZED);
    }
  }

  @Nested
  class ExistingWorkers {

    @Test
    void backfillMarksLegacyWorkersUnverifiedAndKeepsTheirAccounts() throws IOException {
      insertLegacyWorker();

      String sql =
          new ClassPathResource("db/migration/V20261204090200__backfill_worker_profiles.sql")
              .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
      String statement =
          String.join("\n", sql.lines().filter(line -> !line.startsWith("--")).toList())
              .trim()
              .replaceAll(";$", "");
      jdbc.execute(statement);

      assertThat(
              jdbc.queryForObject(
                  "SELECT p.verification_status FROM worker_profiles p JOIN users u"
                      + " ON u.id = p.user_id WHERE u.email = 'legacy@example.com'",
                  String.class))
          .isEqualTo("UNVERIFIED");
      assertThat(
              jdbc.queryForObject(
                  "SELECT full_name FROM users WHERE email = 'legacy@example.com'", String.class))
          .isEqualTo("Legacy Worker");
    }

    @Test
    void legacyWorkerLogsInAsUnverifiedAndCanSubmit() {
      insertLegacyWorker();
      String token = accessToken(login("legacy@example.com", PASSWORD));

      assertThat(get("/api/v1/auth/me", token))
          .bodyJson()
          .extractingPath("$.workerVerificationStatus")
          .isEqualTo("UNVERIFIED");
      MvcTestResult overview = get("/api/v1/worker/verification", token);
      assertThat(overview).bodyJson().extractingPath("$.status").isEqualTo("UNVERIFIED");
      assertThat(overview).bodyJson().extractingPath("$.canSubmit").isEqualTo(true);
      assertThat(get("/api/v1/worker/profile", token)).hasStatus(HttpStatus.FORBIDDEN);

      MvcTestResult withoutFiles =
          submitApplication(token, applicationJson("Legacy Worker", electricalId));
      assertThat(withoutFiles)
          .as("a first application needs all required files")
          .hasStatus(HttpStatus.BAD_REQUEST);

      MvcTestResult submitted =
          multipart("/api/v1/worker/verification/applications")
              .file(jsonPart("data", applicationJson("Legacy Worker", electricalId)))
              .file(png("profilePhoto"))
              .file(png("idCardFront"))
              .file(png("idCardBack"))
              .file(jpeg("portrait"))
              .header(HttpHeaders.AUTHORIZATION, bearer(token))
              .exchange();
      assertThat(submitted).hasStatusOk();
      assertThat(submitted).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
    }

    private void insertLegacyWorker() {
      userService.createUser(
          "Legacy Worker", "legacy@example.com", "0955555555", PASSWORD, Role.WORKER);
    }
  }

  // --- helpers -------------------------------------------------------------------------------

  private String registerAndLogin() {
    assertThat(registerWorker(registrationJson(WORKER_EMAIL, WORKER_PHONE, electricalId), false))
        .hasStatus(HttpStatus.CREATED);
    return accessToken(login(WORKER_EMAIL, PASSWORD));
  }

  private MvcTestResult registerWorker(String data, boolean withCertificates) {
    MockMultipartMvcRequestBuilder request =
        multipart("/api/v1/auth/register/worker")
            .file(jsonPart("data", withEmailVerification(data)))
            .file(png("profilePhoto"))
            .file(png("idCardFront"))
            .file(png("idCardBack"))
            .file(jpeg("portrait"));
    if (withCertificates) {
      request.file(pdf("certificates"));
    }
    return request.exchange();
  }

  private MvcTestResult submitApplication(String token, String data) {
    return multipart("/api/v1/worker/verification/applications")
        .file(jsonPart("data", data))
        .header(HttpHeaders.AUTHORIZATION, bearer(token))
        .exchange();
  }

  private MockMultipartMvcRequestBuilder multipart(String uri) {
    return mvc.post().uri(uri).multipart().header(HttpHeaders.ORIGIN, TRUSTED_ORIGIN);
  }

  private MvcTestResult get(String uri, String token) {
    return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(token)).exchange();
  }

  private long currentApplicationId() {
    return jdbc.queryForObject(
        "SELECT p.current_application_id FROM worker_profiles p JOIN users u ON u.id = p.user_id"
            + " WHERE u.email = ?",
        Long.class,
        WORKER_EMAIL);
  }

  private List<String> eventActions(String email) {
    return jdbc.queryForList(
        "SELECT e.action FROM worker_verification_events e"
            + " JOIN worker_profiles p ON p.id = e.worker_profile_id"
            + " JOIN users u ON u.id = p.user_id WHERE u.email = ? ORDER BY e.id",
        String.class,
        email);
  }

  private long categoryId(String name) {
    return jdbc.queryForObject(
        "SELECT id FROM service_categories WHERE name = ?", Long.class, name);
  }

  private void assertNothingCreated(long filesBefore) throws IOException {
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM worker_profiles", Integer.class)).isZero();
    assertThat(storedFileCount()).isEqualTo(filesBefore);
  }

  private static long storedFileCount() throws IOException {
    if (!Files.exists(STORAGE)) {
      return 0;
    }
    try (Stream<Path> files = Files.walk(STORAGE)) {
      return files.filter(Files::isRegularFile).count();
    }
  }
}
