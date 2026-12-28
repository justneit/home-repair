package com.homerepair.servicerequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class ServiceRequestIntegrationTest extends AbstractIntegrationTest {
  private static final String REQUESTS = "/api/v1/customer/service-requests";
  private static final String ADDRESSES = "/api/v1/customer/addresses";
  private static final String ADDRESS =
      """
      {"label":"HOME","contactName":"Nguyen Van A","contactPhone":"0902345678",
       "provinceCode":"01","wardCode":"00004","streetAddress":"10 Pho Hue","notes":"Cong ben",
       "latitude":21.031,"longitude":105.849}
      """;

  @Autowired private UserService users;
  @Autowired private com.homerepair.booking.service.WorkflowExpiry expiry;

  @Test
  void duplicateDraftsLinkToExistingRequestButDifferentRepairsAreAllowed() throws Exception {
    String token = customer("owner@example.com", "0902345678");
    int addressId = address(token);
    long category = category("Sửa chữa đường nước");
    String data = form(UUID.randomUUID().toString(), category, addressId, "\"ASAP\"", "");
    int id = json(submit(HttpMethod.POST, REQUESTS, token, data), "$.id");
    String copy =
        form(UUID.randomUUID().toString(), category, addressId, "\"FLEXIBLE\"", "")
            .replace("Vòi nước", "VÒI   NƯỚC");
    var duplicate = submit(HttpMethod.POST, REQUESTS, token, copy);
    assertThat(duplicate).hasStatus(HttpStatus.CONFLICT);
    assertThat(duplicate)
        .bodyJson()
        .extractingPath("$.fieldErrors.existingRequestId")
        .isEqualTo(Integer.toString(id));
    assertThat(submit(HttpMethod.POST, REQUESTS, token, copy.replace("bồn rửa chén", "phòng tắm")))
        .hasStatus(HttpStatus.CREATED);
    jdbc.update(
        "UPDATE service_requests SET updated_at=UTC_TIMESTAMP()-INTERVAL 25 HOUR WHERE id=?", id);
    expiry.run();
    expiry.run();
    var expired = request(HttpMethod.GET, REQUESTS + "/" + id, token, null);
    assertThat(expired).bodyJson().extractingPath("$.status").isEqualTo("EXPIRED");
    assertThat(expired).bodyJson().extractingPath("$.reopenable").isEqualTo(true);
    assertThat(request(HttpMethod.POST, REQUESTS + "/" + id + "/reopen", token, null))
        .bodyJson()
        .extractingPath("$.status")
        .isEqualTo("OPEN");
  }

  @Test
  void publishesOnceWithSnapshotsAndPrivateAttachments() throws Exception {
    String token = customer("owner@example.com", "0902345678");
    String other = customer("other@example.com", "0912345678");
    int addressId = address(token);
    String clientId = UUID.randomUUID().toString();
    String data = form(clientId, category("Sửa chữa đường nước"), addressId, "\"ASAP\"", "");

    var created = submit(HttpMethod.POST, REQUESTS, token, data, png("leak.png"), mp4());
    assertThat(created).hasStatus(HttpStatus.CREATED);
    int id = json(created, "$.id");
    assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("OPEN");
    assertThat(created).bodyJson().extractingPath("$.editable").isEqualTo(true);
    assertThat(created).bodyJson().extractingPath("$.address.contactPhone").isEqualTo("0902345678");
    assertThat(created).bodyJson().extractingPath("$.address.latitude").isEqualTo(21.031);
    assertThat(created).bodyJson().extractingPath("$.events[0].action").isEqualTo("CREATED");
    assertThat(created).bodyJson().extractingPath("$.attachments[0].mediaType").isEqualTo("IMAGE");
    assertThat(created).bodyJson().extractingPath("$.attachments[1].mediaType").isEqualTo("VIDEO");
    assertThat(created).bodyJson().doesNotHavePath("$.clientRequestId");

    // The same draft submitted again returns the existing request instead of a duplicate.
    var repeated = submit(HttpMethod.POST, REQUESTS, token, data, png("leak.png"));
    assertThat(repeated).hasStatus(HttpStatus.OK);
    assertThat(repeated).bodyJson().extractingPath("$.id").isEqualTo(id);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM service_requests", Integer.class))
        .isEqualTo(1);

    // Later address book changes do not affect the published request.
    assertThat(
            request(
                HttpMethod.PUT,
                ADDRESSES + "/" + addressId,
                token,
                ADDRESS.replace("10 Pho Hue", "99 Pho Moi").replace("105.849", "106.1")))
        .hasStatus(HttpStatus.OK);
    var detail = request(HttpMethod.GET, REQUESTS + "/" + id, token, null);
    assertThat(detail).bodyJson().extractingPath("$.address.streetAddress").isEqualTo("10 Pho Hue");

    assertThat(detail).bodyJson().extractingPath("$.address.longitude").isEqualTo(105.849);

    int photoId = json(created, "$.attachments[0].id");
    String photoPath = REQUESTS + "/" + id + "/attachments/" + photoId;
    var photo = request(HttpMethod.GET, photoPath, token, null);
    assertThat(photo).hasStatus(HttpStatus.OK);
    assertThat(photo.getResponse().getContentType()).isEqualTo("image/png");
    assertThat(photo.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
    assertThat(photo.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");

    // Other customers, workers and guests cannot see the request or its files.
    assertThat(request(HttpMethod.GET, REQUESTS + "/" + id, other, null))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(request(HttpMethod.GET, photoPath, other, null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(request(HttpMethod.GET, photoPath, null, null)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(request(HttpMethod.GET, REQUESTS, other, null))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(0);
    users.createUser("Worker", "worker@example.com", "0932345678", PASSWORD, Role.WORKER);
    String worker = accessToken(login("worker@example.com", PASSWORD));
    assertThat(request(HttpMethod.GET, REQUESTS + "/" + id, worker, null))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertThat(submit(HttpMethod.POST, REQUESTS, null, data)).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void validatesCategoryAddressScheduleAndAttachments() throws Exception {
    String token = customer("owner@example.com", "0902345678");
    String other = customer("other@example.com", "0912345678");
    int addressId = address(token);
    int foreignAddress = address(other);
    long category = category("Sửa khóa");

    var past = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1);
    var invalid =
        submit(
            HttpMethod.POST,
            REQUESTS,
            token,
            form(
                UUID.randomUUID().toString(),
                category,
                foreignAddress,
                "\"SPECIFIC\",\"preferredDate\":\"%s\",\"preferredTime\":\"09:00\"".formatted(past),
                ""));
    assertThat(invalid).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(invalid).bodyJson().hasPath("$.fieldErrors.addressId");
    assertThat(invalid).bodyJson().hasPath("$.fieldErrors.preferredDate");

    jdbc.update("UPDATE service_categories SET active = FALSE WHERE id = ?", category);
    var inactive =
        submit(
            HttpMethod.POST,
            REQUESTS,
            token,
            form(UUID.randomUUID().toString(), category, addressId, "\"FLEXIBLE\"", ""));
    assertThat(inactive).bodyJson().hasPath("$.fieldErrors.categoryId");
    jdbc.update("UPDATE service_categories SET active = TRUE WHERE id = ?", category);

    String valid = form(UUID.randomUUID().toString(), category, addressId, "\"TODAY\"", "");
    var fake = new MockMultipartFile("attachments", "x.png", "image/png", new byte[] {1, 2, 3});
    assertThat(submit(HttpMethod.POST, REQUESTS, token, valid, fake))
        .bodyJson()
        .hasPath("$.fieldErrors.attachments");
    assertThat(submit(HttpMethod.POST, REQUESTS, token, valid, mp4(), mp4()))
        .bodyJson()
        .hasPath("$.fieldErrors.attachments");
    var many = new MockMultipartFile[7];
    for (int i = 0; i < many.length; i++) many[i] = png("p" + i + ".png");
    assertThat(submit(HttpMethod.POST, REQUESTS, token, valid, many))
        .bodyJson()
        .hasPath("$.fieldErrors.attachments");

    var tooShort =
        submit(
            HttpMethod.POST,
            REQUESTS,
            token,
            valid.replace("Vòi nước bồn rửa chén bị rỉ nước liên tục cả ngày", "Hỏng"));
    assertThat(tooShort).bodyJson().hasPath("$.fieldErrors.description");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM service_requests", Integer.class))
        .isZero();

    var today = submit(HttpMethod.POST, REQUESTS, token, valid);
    assertThat(today).hasStatus(HttpStatus.CREATED);
    assertThat(today)
        .bodyJson()
        .extractingPath("$.schedule.preferredDate")
        .isEqualTo(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString());
  }

  @Test
  void editsCancelsAndKeepsHistory() throws Exception {
    String token = customer("owner@example.com", "0902345678");
    String other = customer("other@example.com", "0912345678");
    int addressId = address(token);
    long category = category("Điện dân dụng");
    var created =
        submit(
            HttpMethod.POST,
            REQUESTS,
            token,
            form(UUID.randomUUID().toString(), category, addressId, "\"ASAP\"", ""),
            png("a.png"),
            png("b.png"));
    int id = json(created, "$.id");
    int removed = json(created, "$.attachments[0].id");
    String path = REQUESTS + "/" + id;

    var tomorrow = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
    String edit =
        form(
                null,
                category,
                null,
                "\"SPECIFIC\",\"preferredDate\":\"%s\",\"preferredTime\":\"14:30\""
                    .formatted(tomorrow),
                ",\"estimatedBudget\":300000,\"removedAttachmentIds\":[%d]".formatted(removed))
            .replace("\"addressId\":null,", "");
    assertThat(submit(HttpMethod.PUT, path, other, edit)).hasStatus(HttpStatus.NOT_FOUND);
    var updated = submit(HttpMethod.PUT, path, token, edit, mp4());
    assertThat(updated).hasStatus(HttpStatus.OK);
    assertThat(updated).bodyJson().extractingPath("$.schedule.preferredTime").isEqualTo("14:30:00");
    assertThat(updated).bodyJson().extractingPath("$.estimatedBudget").isEqualTo(300000);
    assertThat(updated).bodyJson().extractingPath("$.attachments.length()").isEqualTo(2);
    assertThat(updated)
        .bodyJson()
        .extractingPath("$.address.streetAddress")
        .isEqualTo("10 Pho Hue");
    assertThat(request(HttpMethod.GET, path + "/attachments/" + removed, token, null))
        .hasStatus(HttpStatus.NOT_FOUND);

    assertThat(request(HttpMethod.POST, path + "/cancel", token, "{\"reason\":\" \"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(request(HttpMethod.POST, path + "/cancel", other, "{\"reason\":\"Không cần nữa\"}"))
        .hasStatus(HttpStatus.NOT_FOUND);
    var cancelled =
        request(HttpMethod.POST, path + "/cancel", token, "{\"reason\":\"  Đã tự sửa được  \"}");
    assertThat(cancelled).hasStatus(HttpStatus.OK);
    assertThat(cancelled).bodyJson().extractingPath("$.status").isEqualTo("CANCELLED");
    assertThat(cancelled).bodyJson().extractingPath("$.editable").isEqualTo(false);
    assertThat(cancelled)
        .bodyJson()
        .extractingPath("$.cancellationReason")
        .isEqualTo("Đã tự sửa được");
    assertThat(cancelled)
        .bodyJson()
        .extractingPath("$.events[*].action")
        .isEqualTo(List.of("CREATED", "UPDATED", "CANCELLED"));

    assertThat(request(HttpMethod.POST, path + "/cancel", token, "{\"reason\":\"Lần nữa nhé\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(submit(HttpMethod.PUT, path, token, edit))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("SERVICE_REQUEST_STATUS_CONFLICT");

    // Cancelled requests stay in the list and can be filtered and searched.
    var second =
        submit(
            HttpMethod.POST,
            REQUESTS,
            token,
            form(UUID.randomUUID().toString(), category, addressId, "\"FLEXIBLE\"", "")
                .replace("Vòi nước bị rò rỉ", "Ổ cắm phòng khách bị cháy"));
    assertThat(second).hasStatus(HttpStatus.CREATED);
    assertThat(request(HttpMethod.GET, REQUESTS + "?status=CANCELLED", token, null))
        .bodyJson()
        .extractingPath("$.items[*].id")
        .isEqualTo(List.of(id));
    var search = request(HttpMethod.GET, REQUESTS + "?q=o cam&size=5", token, null);
    assertThat(search).bodyJson().extractingPath("$.totalElements").isEqualTo(1);
    assertThat(search)
        .bodyJson()
        .extractingPath("$.items[0].title")
        .isEqualTo("Ổ cắm phòng khách bị cháy");
    assertThat(request(HttpMethod.GET, REQUESTS + "?q=100%", token, null))
        .bodyJson()
        .extractingPath("$.totalElements")
        .isEqualTo(0);
  }

  private String customer(String email, String phone) {
    assertThat(register(email, phone, "CUSTOMER")).hasStatus(HttpStatus.CREATED);
    return accessToken(login(email, PASSWORD));
  }

  private int address(String token) {
    var result = request(HttpMethod.POST, ADDRESSES, token, ADDRESS);
    assertThat(result).hasStatus(HttpStatus.CREATED);
    return json(result, "$.id");
  }

  private long category(String name) {
    return jdbc.queryForObject(
        "SELECT id FROM service_categories WHERE name = ?", Long.class, name);
  }

  private static String form(
      String clientId, long category, Integer addressId, String schedule, String extra) {
    return """
    {"clientRequestId":%s,"categoryId":%d,"title":"Vòi nước bị rò rỉ",
     "description":"Vòi nước bồn rửa chén bị rỉ nước liên tục cả ngày",
     "addressId":%s,"scheduleType":%s%s}
    """
        .formatted(
            clientId == null ? "null" : "\"" + clientId + "\"",
            category,
            addressId,
            schedule,
            extra);
  }

  private MvcTestResult submit(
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
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    return mvc.perform(request);
  }

  private MvcTestResult request(HttpMethod method, String uri, String token, String json) {
    var request = mvc.method(method).uri(uri);
    if (token != null) request.header(HttpHeaders.AUTHORIZATION, bearer(token));
    if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
    return request.exchange();
  }

  private static MockMultipartFile png(String name) throws Exception {
    var output = new ByteArrayOutputStream();
    ImageIO.write(new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB), "png", output);
    return new MockMultipartFile("attachments", name, "image/png", output.toByteArray());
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
