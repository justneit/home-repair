package com.homerepair.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class CustomerAccountIntegrationTest extends AbstractIntegrationTest {
  private static final String ACCOUNT = "/api/v1/customer";
  private static final String PHOTO = ACCOUNT + "/profile/photo";
  private static final String ADDRESSES = ACCOUNT + "/addresses";
  private static final String EMAIL = "profile@example.com";
  private static final String OTHER_EMAIL = "other@example.com";
  private static final String ADDRESS =
      """
      {"label":"HOME","contactName":"Nguyen Van A","contactPhone":"0902345678",
       "provinceCode":"01","wardCode":"00004","streetAddress":"10 Pho Hue","notes":"Cong ben"}
      """;

  @Autowired private UserService users;

  @Test
  void updatesTheCurrentCustomerAndRetainsReadOnlyDataAcrossRefresh() {
    var session = customer(EMAIL, "0902345678");
    customer(OTHER_EMAIL, "0912345678");
    String token = accessToken(session);
    var profile = request(HttpMethod.GET, ACCOUNT + "/profile", token, null);
    assertThat(profile).hasStatus(HttpStatus.OK);
    assertThat(profile).bodyJson().hasPath("$.createdAt");
    assertThat(profile).bodyJson().doesNotHavePath("$.passwordHash");
    assertThat(
            request(
                HttpMethod.PATCH,
                ACCOUNT + "/profile",
                token,
                """
                {"fullName":"Another Name","phoneNumber":"+84 91 234 5678"}
                """))
        .hasStatus(HttpStatus.CONFLICT);
    var result =
        request(
            HttpMethod.PATCH,
            ACCOUNT + "/profile",
            token,
            """
            {"fullName":"  Nguyen   Thi Lan  ","phoneNumber":"+84 90 123 4567","email":"forged@example.com"}
            """);
    assertThat(result).hasStatus(HttpStatus.OK);
    assertThat(result).bodyJson().extractingPath("$.email").isEqualTo(EMAIL);
    assertThat(result).bodyJson().extractingPath("$.phoneNumber").isEqualTo("0901234567");
    assertThat(result).bodyJson().extractingPath("$.fullName").isEqualTo("Nguyen Thi Lan");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.createdAt")
        .isEqualTo(json(profile, "$.createdAt"));
    assertThat(refresh(refreshCookieValue(session)))
        .bodyJson()
        .extractingPath("$.user.fullName")
        .isEqualTo("Nguyen Thi Lan");
    assertThat(request(HttpMethod.GET, ACCOUNT + "/profile", null, null))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    users.createUser(
        "Admin Account", "profile-admin@example.com", "0982345678", PASSWORD, Role.ADMIN);
    assertThat(
            request(
                HttpMethod.GET,
                ACCOUNT + "/profile",
                accessToken(login("profile-admin@example.com", PASSWORD)),
                null))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void uploadsReplacesAndRemovesPrivatePhotos() throws Exception {
    var session = customer(EMAIL, "0902345678");
    String token = accessToken(session);
    String otherToken = accessToken(customer(OTHER_EMAIL, "0912345678"));
    var badPhoto = new MockMultipartFile("photo", "fake.png", "image/png", new byte[] {1, 2, 3});
    assertThat(upload(token, badPhoto)).hasStatus(HttpStatus.BAD_REQUEST);
    var image = new BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB);
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    var photo = new MockMultipartFile("photo", "avatar.png", "image/png", output.toByteArray());
    var saved = upload(token, photo);
    assertThat(saved).hasStatus(HttpStatus.OK);
    String url = json(saved, "$.avatarUrl");
    var fetched = request(HttpMethod.GET, "/api" + url, token, null);
    assertThat(fetched).hasStatus(HttpStatus.OK);
    assertThat(fetched.getResponse().getContentType()).isEqualTo("image/png");
    assertThat(fetched.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
        .contains("no-store", "private");
    assertThat(request(HttpMethod.GET, "/api" + url, otherToken, null))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(request(HttpMethod.GET, "/api" + url, null, null))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    var replaced = upload(token, photo);
    assertThat(replaced).bodyJson().extractingPath("$.avatarUrl").isNotEqualTo(url);
    assertThat(refresh(refreshCookieValue(session)))
        .bodyJson()
        .extractingPath("$.user.avatarUrl")
        .isEqualTo(json(replaced, "$.avatarUrl"));
    assertThat(request(HttpMethod.DELETE, PHOTO, token, null))
        .bodyJson()
        .doesNotHavePath("$.avatarUrl");
    assertThat(request(HttpMethod.GET, PHOTO, token, null)).hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void listsOnlyStreetsForTheSelectedWard() {
    String token = accessToken(customer(EMAIL, "0902345678"));
    String path = ACCOUNT + "/locations/provinces/48/wards/20200/streets";
    var result = request(HttpMethod.GET, path, token, null);
    assertThat(result).hasStatus(HttpStatus.OK);
    assertThat(result)
        .bodyJson()
        .extractingPath("$")
        .asArray()
        .contains("Đường Tôn Đức Thắng")
        .doesNotContain("Phố Hàng Bè");
    assertThat(request(HttpMethod.GET, path.replace("48", "01"), token, null))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void managesDefaultAddressesAndRestrictsMutationsToTheOwner() {
    String token = accessToken(customer(EMAIL, "0902345678"));
    String other = accessToken(customer(OTHER_EMAIL, "0912345678"));
    var first = request(HttpMethod.POST, ADDRESSES, token, ADDRESS);
    assertThat(first).hasStatus(HttpStatus.CREATED);
    assertThat(first).bodyJson().extractingPath("$.isDefault").isEqualTo(true);
    assertThat(first).bodyJson().extractingPath("$.wardName").isEqualTo("Phường Ba Đình");
    var second = request(HttpMethod.POST, ADDRESSES, token, ADDRESS.replace("HOME", "WORK"));
    assertThat(second).bodyJson().extractingPath("$.isDefault").isEqualTo(false);
    String a = ADDRESSES + "/" + json(first, "$.id");
    String b = ADDRESSES + "/" + json(second, "$.id");
    assertThat(request(HttpMethod.GET, ADDRESSES, other, null)).bodyJson().isEqualTo("[]");
    assertThat(request(HttpMethod.PUT, b, other, ADDRESS)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(request(HttpMethod.PUT, b + "/default", other, null))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(request(HttpMethod.DELETE, b, other, null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(request(HttpMethod.PUT, b, token, ADDRESS.replace("00004", "26734")))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(request(HttpMethod.PUT, b, token, ADDRESS.replace("HOME", "OTHER")))
        .bodyJson()
        .extractingPath("$.label")
        .isEqualTo("OTHER");
    assertThat(request(HttpMethod.PUT, b + "/default", token, null))
        .bodyJson()
        .extractingPath("$.isDefault")
        .isEqualTo(true);
    var listed = request(HttpMethod.GET, ADDRESSES, token, null);
    assertThat(listed).bodyJson().extractingPath("$[1].isDefault").isEqualTo(false);
    assertThat(request(HttpMethod.DELETE, b, token, null)).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(request(HttpMethod.GET, ADDRESSES, token, null))
        .bodyJson()
        .extractingPath("$[0].isDefault")
        .isEqualTo(true);
    assertThat(request(HttpMethod.DELETE, a, token, null)).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(request(HttpMethod.GET, ADDRESSES, token, null)).bodyJson().isEqualTo("[]");
  }

  @Test
  void validatesAndPersistsOptionalAddressCoordinates() {
    String token = accessToken(customer(EMAIL, "0902345678"));
    String pinned = ADDRESS.strip().replace("}", ",\"latitude\":21.031,\"longitude\":105.849}");
    var created = request(HttpMethod.POST, ADDRESSES, token, pinned);
    assertThat(created).hasStatus(HttpStatus.CREATED);
    String path = ADDRESSES + "/" + json(created, "$.id");
    assertThat(request(HttpMethod.GET, ADDRESSES, token, null))
        .bodyJson()
        .extractingPath("$[0].latitude")
        .isEqualTo(21.031);
    assertThat(request(HttpMethod.PUT, path, token, pinned.replace("21.031", "91")))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(request(HttpMethod.PUT, path, token, pinned.replace(",\"longitude\":105.849", "")))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(request(HttpMethod.PUT, path, token, pinned.replace("105.849", "181")))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(request(HttpMethod.PUT, path, token, ADDRESS))
        .bodyJson()
        .extractingPath("$.latitude")
        .isNull();
  }

  @Test
  void serializesConcurrentCreationAndDefaultChanges() throws Exception {
    String token = accessToken(customer(EMAIL, "0902345678"));
    var readyToCreate = new CyclicBarrier(2);
    var readyToSet = new CyclicBarrier(2);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var first =
          pool.submit(() -> {
            readyToCreate.await(5, TimeUnit.SECONDS);
            return request(HttpMethod.POST, ADDRESSES, token, ADDRESS);
          });
      var second =
          pool.submit(() -> {
            readyToCreate.await(5, TimeUnit.SECONDS);
            return request(HttpMethod.POST, ADDRESSES, token, ADDRESS);
          });
      var a = first.get(10, TimeUnit.SECONDS);
      var b = second.get(10, TimeUnit.SECONDS);
      assertThat(a).hasStatus(HttpStatus.CREATED);
      assertThat(b).hasStatus(HttpStatus.CREATED);
      assertThat((Boolean) json(a, "$.isDefault")).isNotEqualTo(json(b, "$.isDefault"));
      var setA =
          pool.submit(() -> {
            readyToSet.await(5, TimeUnit.SECONDS);
            return request(
                HttpMethod.PUT, ADDRESSES + "/" + json(a, "$.id") + "/default", token, null);
          });
      var setB =
          pool.submit(() -> {
            readyToSet.await(5, TimeUnit.SECONDS);
            return request(
                HttpMethod.PUT, ADDRESSES + "/" + json(b, "$.id") + "/default", token, null);
          });
      assertThat(setA.get(10, TimeUnit.SECONDS)).hasStatus(HttpStatus.OK);
      assertThat(setB.get(10, TimeUnit.SECONDS)).hasStatus(HttpStatus.OK);
    }
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM customer_addresses WHERE default_marker = 1", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void validatesPasswordThenInvalidatesAllExistingCredentials() {
    var session = customer(EMAIL, "0902345678");
    var second = login(EMAIL, PASSWORD);
    String token = accessToken(session);
    String path = ACCOUNT + "/settings/password";
    String data =
        """
        {"currentPassword":"%s","newPassword":"NewPassword123","confirmPassword":"%s"}
        """;
    assertThat(
            request(
                HttpMethod.PUT, path, token, data.formatted("wrong-password", "NewPassword123")))
        .bodyJson()
        .hasPath("$.fieldErrors.currentPassword");
    assertThat(request(HttpMethod.PUT, path, token, data.formatted(PASSWORD, "mismatch")))
        .bodyJson()
        .hasPath("$.fieldErrors.confirmPassword");
    var changed = request(HttpMethod.PUT, path, token, data.formatted(PASSWORD, "NewPassword123"));
    assertThat(changed).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(changed.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    assertThat(request(HttpMethod.GET, ACCOUNT + "/profile", token, null))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(request(HttpMethod.GET, "/api/v1/auth/me", accessToken(second), null))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(refresh(refreshCookieValue(session))).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(refresh(refreshCookieValue(second))).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(login(EMAIL, PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
    var newSession = login(EMAIL, "NewPassword123");
    assertThat(newSession).hasStatus(HttpStatus.OK);
    assertThat(refresh(refreshCookieValue(newSession))).hasStatus(HttpStatus.OK);
  }

  private MvcTestResult customer(String email, String phone) {
    assertThat(register(email, phone, "CUSTOMER")).hasStatus(HttpStatus.CREATED);
    var session = login(email, PASSWORD);
    assertThat(session).hasStatus(HttpStatus.OK);
    return session;
  }

  private MvcTestResult upload(String token, MockMultipartFile photo) {
    return mvc.perform(
        multipart(HttpMethod.PUT, PHOTO)
            .file(photo)
            .header(HttpHeaders.AUTHORIZATION, bearer(token)));
  }

  private MvcTestResult request(HttpMethod method, String uri, String token, String json) {
    var request = mvc.method(method).uri(uri);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
    return request.exchange();
  }
}
