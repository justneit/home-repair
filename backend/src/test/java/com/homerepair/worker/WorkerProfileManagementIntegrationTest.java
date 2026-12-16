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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class WorkerProfileManagementIntegrationTest extends AbstractIntegrationTest {
  private static final String MANAGE = "/api/v1/worker/profile/manage";
  private static final String VERIFY = "/api/v1/worker/verification";
  private static final String ADMIN = "/api/v1/admin/worker-verifications";
  private static final String EMAIL = "profile-worker@example.com";

  @Autowired private UserService users;
  private String workerToken;
  private String adminToken;
  private String refreshToken;
  private long profileId;
  private long originalApplication;
  private long electrical;
  private long airConditioning;

  @BeforeEach
  void registerWorker() {
    electrical = category("Điện dân dụng");
    airConditioning = category("Sửa chữa máy lạnh");
    MvcTestResult registration =
        post("/api/v1/auth/register/worker")
            .multipart()
            .file(
                jsonPart(
                    "data",
                    withEmailVerification(registrationJson(EMAIL, "0912345678", electrical))))
            .file(png("profilePhoto"))
            .file(png("idCardFront"))
            .file(png("idCardBack"))
            .file(jpeg("portrait"))
            .file(pdf("certificates"))
            .exchange();
    assertThat(registration).hasStatus(HttpStatus.CREATED);
    MvcTestResult login = login(EMAIL, PASSWORD);
    workerToken = accessToken(login);
    refreshToken = refreshCookieValue(login);
    users.createUser("Kiểm duyệt", "profile-admin@example.com", "0900000010", PASSWORD, Role.ADMIN);
    adminToken = accessToken(login("profile-admin@example.com", PASSWORD));
    profileId = jdbc.queryForObject("SELECT id FROM worker_profiles", Long.class);
    originalApplication = currentApplication();
  }

  @Test
  void ordinaryEditsPublishWithoutApprovalAndOnlyApprovedActiveWorkersCanReceiveJobs() {
    assertThat(get(publicPath(), null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(publicPath() + "/photo", null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(MANAGE, workerToken))
        .bodyJson()
        .extractingPath("$.verificationStatus")
        .isEqualTo("PENDING");
    assertThat(availability("AVAILABLE")).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(
            put("/contact", "{\"phoneNumber\":\"0911111111\",\"fullName\":\"Đổi tên trái phép\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(put("/introduction", "{\"introduction\":\"Chuyên sửa chữa điện dân dụng.\"}"))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(
            put("/service-areas", "{\"areas\":[{\"provinceCode\":\"79\",\"wardCode\":\"00004\"}]}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            put(
                "/service-areas",
                """
                {"areas":[{"provinceCode":"01","wardCode":"00004"},
                          {"provinceCode":"01","wardCode":"00004"},{"provinceCode":"79"}]}
                """))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(decide(originalApplication, "approve", null)).hasStatusOk();
    assertThat(availability("AVAILABLE")).hasStatus(HttpStatus.NO_CONTENT);

    MvcTestResult mine = get(MANAGE, workerToken);
    assertThat(mine).bodyJson().extractingPath("$.phoneNumber").isEqualTo("0911111111");
    assertThat(mine).bodyJson().extractingPath("$.fullName").isEqualTo("Tran Van Tho");
    assertThat(mine).bodyJson().extractingPath("$.serviceAreas").asList().hasSize(2);

    MvcTestResult published = get(publicPath(), null);
    assertThat(published).hasStatusOk();
    assertThat(published).bodyJson().extractingPath("$.availability").isEqualTo("AVAILABLE");
    assertThat(published)
        .bodyJson()
        .extractingPath("$.introduction")
        .isEqualTo("Chuyên sửa chữa điện dân dụng.");
    assertThat(published)
        .bodyJson()
        .extractingPath("$.serviceAreas")
        .asList()
        .contains("Phường Ba Đình, Thành phố Hà Nội");
    assertThat(
            new String(
                published.getResponse().getContentAsByteArray(),
                java.nio.charset.StandardCharsets.UTF_8))
        .doesNotContain(
            "residentialAddress",
            "dateOfBirth",
            "email",
            "phoneNumber",
            "documents",
            "storageKey",
            "ratings",
            "reviews",
            "0911111111",
            "Nguyễn Trãi");
    assertThat(get(publicPath() + "/photo", null)).hasStatusOk();
    assertThat(availability("UNAVAILABLE")).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get(publicPath(), null))
        .bodyJson()
        .extractingPath("$.availability")
        .isEqualTo("UNAVAILABLE");

    jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE email = ?", EMAIL);
    assertThat(get(publicPath(), null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(availability("AVAILABLE")).hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void revisionsKeepApprovedIdentityPhotoExperienceAndPermissionsUntilAnAdministratorApproves()
      throws Exception {
    assertThat(decide(originalApplication, "approve", null)).hasStatusOk();
    byte[] approvedPhoto = get(publicPath() + "/photo", null).getResponse().getContentAsByteArray();

    assertThat(submitRevision("Tên Chờ Duyệt")).hasStatusOk();
    long rejected = currentApplication();
    assertThat(submitRevision("Lần gửi trùng")).hasStatus(HttpStatus.CONFLICT);
    MvcTestResult pending = get(publicPath(), null);
    assertThat(pending).bodyJson().extractingPath("$.displayName").isEqualTo("Tran Van Tho");
    assertThat(pending).bodyJson().extractingPath("$.yearsOfExperience").isEqualTo(5);
    assertThat(pending)
        .bodyJson()
        .extractingPath("$.serviceCategories[0].id")
        .isEqualTo((int) electrical);
    assertThat(get(publicPath() + "/photo", null).getResponse().getContentAsByteArray())
        .isEqualTo(approvedPhoto);
    assertThat(get(VERIFY, workerToken))
        .bodyJson()
        .extractingPath("$.currentApplication.status")
        .isEqualTo("PENDING");
    assertThat(get(ADMIN + "?status=APPROVED", adminToken))
        .bodyJson()
        .extractingPath("$.items[0].applicationId")
        .isEqualTo((int) originalApplication);

    assertThat(decide(rejected, "reject", "{\"reason\":\"Ảnh cần rõ hơn\"}")).hasStatusOk();
    assertThat(get(publicPath(), null))
        .bodyJson()
        .extractingPath("$.displayName")
        .isEqualTo("Tran Van Tho");
    assertThat(submitRevision("Trần Văn Thợ")).hasStatusOk();
    long approved = currentApplication();
    assertThat(decide(approved, "approve", null)).hasStatusOk();
    MvcTestResult published = get(publicPath(), null);
    assertThat(published).bodyJson().extractingPath("$.displayName").isEqualTo("Trần Văn Thợ");
    assertThat(published).bodyJson().extractingPath("$.yearsOfExperience").isEqualTo(7);
    assertThat(published)
        .bodyJson()
        .extractingPath("$.serviceCategories[0].id")
        .isEqualTo((int) airConditioning);
    assertThat(get(publicPath() + "/photo", null).getResponse().getContentAsByteArray())
        .isNotEqualTo(approvedPhoto);
    assertThat(get(ADMIN + "/" + approved, adminToken))
        .bodyJson()
        .extractingPath("$.applications")
        .asList()
        .hasSize(3);
    assertThat(decide(originalApplication, "revoke", "{\"reason\":\"Đã có bản duyệt mới\"}"))
        .hasStatus(HttpStatus.CONFLICT);

    assertThat(availability("AVAILABLE")).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(submitRevision("Tên Mới")).hasStatusOk();
    assertThat(decide(approved, "revoke", "{\"reason\":\"Thu hồi xác minh\"}")).hasStatusOk();
    assertThat(get(publicPath(), null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(publicPath() + "/photo", null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get(MANAGE, workerToken))
        .bodyJson()
        .extractingPath("$.availability")
        .isEqualTo("UNAVAILABLE");
    assertThat(availability("AVAILABLE")).hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void validatesPortfolioImagesAndLimitsAndEnforcesItemOwnership() {
    assertThat(upload(fakeImage("photo"))).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            upload(
                new MockMultipartFile(
                    "photo", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1])))
        .hasStatus(HttpStatus.BAD_REQUEST);
    MvcTestResult created = upload(png("photo"));
    assertThat(created).hasStatus(HttpStatus.CREATED);
    int id = json(created, "$.id");
    String photoPath = "/portfolio/" + id + "/photo";
    assertThat(get(MANAGE + photoPath, workerToken)).hasStatusOk();
    assertThat(get(publicPath() + photoPath, null)).hasStatus(HttpStatus.NOT_FOUND);

    users.createUser("Thợ Khác", "other-profile@example.com", "0900000011", PASSWORD, Role.WORKER);
    jdbc.update(
        "INSERT INTO worker_profiles (user_id, verification_status, created_at, updated_at)"
            + " SELECT id, 'UNVERIFIED', NOW(6), NOW(6) FROM users WHERE email = 'other-profile@example.com'");
    String other = accessToken(login("other-profile@example.com", PASSWORD));
    assertThat(get(MANAGE + photoPath, other)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(
            mvc.delete()
                .uri(MANAGE + "/portfolio/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer(other))
                .exchange())
        .hasStatus(HttpStatus.NOT_FOUND);

    assertThat(decide(originalApplication, "approve", null)).hasStatusOk();
    assertThat(get(publicPath() + photoPath, null)).hasStatusOk();
    assertThat(
            put(
                "/portfolio/" + id,
                "{\"title\":\"Lắp đèn\",\"description\":\"Thay đèn phòng khách\"}"))
        .hasStatusOk();
    assertThat(get(publicPath(), null))
        .bodyJson()
        .extractingPath("$.portfolio[0].title")
        .isEqualTo("Lắp đèn");
    for (int i = 1; i < 12; i++) {
      assertThat(upload(png("photo"))).hasStatus(HttpStatus.CREATED);
    }
    assertThat(upload(png("photo"))).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            mvc.delete()
                .uri(MANAGE + "/portfolio/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer(workerToken))
                .exchange())
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get(publicPath() + photoPath, null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(upload(png("photo"))).hasStatus(HttpStatus.CREATED);
  }

  @Test
  void requiresWorkerAuthorizationAndInvalidatesBothSessionTokensAfterPasswordChange() {
    assertThat(get(MANAGE, null)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(get(MANAGE, adminToken)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(register("profile-customer@example.com", "0900000012", "CUSTOMER"))
        .hasStatus(HttpStatus.CREATED);
    String customer = accessToken(login("profile-customer@example.com", PASSWORD));
    assertThat(get(MANAGE, customer)).hasStatus(HttpStatus.FORBIDDEN);
    assertThat(
            put(
                "/password",
                "{\"currentPassword\":\"WrongPassword\",\"newPassword\":\"NewPassword123\",\"confirmPassword\":\"NewPassword123\"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(
            put(
                "/password",
                """
                {"currentPassword":"%s","newPassword":"NewPassword123","confirmPassword":"NewPassword123"}
                """
                    .formatted(PASSWORD)))
        .hasStatus(HttpStatus.NO_CONTENT);
    assertThat(get(MANAGE, workerToken)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(get(VERIFY, workerToken)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(refresh(refreshToken)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(login(EMAIL, PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(login(EMAIL, "NewPassword123")).hasStatusOk();
  }

  private long category(String name) {
    return jdbc.queryForObject(
        "SELECT id FROM service_categories WHERE name = ?", Long.class, name);
  }

  private long currentApplication() {
    return jdbc.queryForObject(
        "SELECT current_application_id FROM worker_profiles WHERE id = ?", Long.class, profileId);
  }

  private String publicPath() {
    return "/api/v1/workers/" + profileId;
  }

  private MvcTestResult get(String path, String token) {
    var request = mvc.get().uri(path);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return request.exchange();
  }

  private MvcTestResult availability(String status) {
    return put("/availability", "{\"availability\":\"" + status + "\"}");
  }

  private MvcTestResult put(String path, String body) {
    return mvc.put()
        .uri(MANAGE + path)
        .header(HttpHeaders.AUTHORIZATION, bearer(workerToken))
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .exchange();
  }

  private MvcTestResult decide(long id, String action, String reason) {
    var request =
        post(ADMIN + "/" + id + "/" + action).header(HttpHeaders.AUTHORIZATION, bearer(adminToken));
    if (reason != null) request.contentType(MediaType.APPLICATION_JSON).content(reason);
    return request.exchange();
  }

  private MvcTestResult submitRevision(String name) {
    return post(VERIFY + "/applications")
        .multipart()
        .header(HttpHeaders.AUTHORIZATION, bearer(workerToken))
        .file(jsonPart("data", applicationJson(name, airConditioning)))
        .file(jpeg("profilePhoto"))
        .exchange();
  }

  private MvcTestResult upload(MockMultipartFile photo) {
    return post(MANAGE + "/portfolio")
        .multipart()
        .header(HttpHeaders.AUTHORIZATION, bearer(workerToken))
        .file(jsonPart("data", "{}"))
        .file(photo)
        .exchange();
  }
}
