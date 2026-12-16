package com.homerepair.servicecategory;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class ServiceCategoryIntegrationTest extends AbstractIntegrationTest {

  private static final String ADMIN_PATH = "/api/v1/admin/service-categories";

  @Autowired private UserService userService;
  private String adminToken;

  @BeforeEach
  void createAdmin() {
    userService.createUser("Admin", "admin@example.com", "0900000000", PASSWORD, Role.ADMIN);
    adminToken = accessToken(login("admin@example.com", PASSWORD));
  }

  @Test
  void publicListContainsSeededActiveCategoriesInDisplayOrder() {
    MvcTestResult result = mvc.get().uri("/api/v1/service-categories").exchange();

    assertThat(result).hasStatusOk();
    List<String> names = json(result, "$[*].name");
    assertThat(names)
        .containsExactly(
            "Điện dân dụng",
            "Sửa chữa đường nước",
            "Sửa chữa máy lạnh",
            "Sửa chữa điện gia dụng",
            "Sửa khóa",
            "Sơn và sửa chữa nhà",
            "Mộc và nội thất",
            "Dịch vụ sửa chữa khác");
  }

  @Test
  void adminCreatesUpdatesDeactivatesAndActivates() {
    MvcTestResult created = save(mvc.post().uri(ADMIN_PATH), "Test Camera", 5);
    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created).bodyJson().extractingPath("$.active").isEqualTo(true);
    Integer id = json(created, "$.id");

    MvcTestResult updated = save(mvc.put().uri(ADMIN_PATH + "/" + id), "Test Camera an ninh", 95);
    assertThat(updated).hasStatusOk();
    assertThat(updated).bodyJson().extractingPath("$.name").isEqualTo("Test Camera an ninh");

    assertThat(adminPost(ADMIN_PATH + "/" + id + "/deactivate"))
        .bodyJson()
        .extractingPath("$.active")
        .isEqualTo(false);
    List<String> publicNames =
        json(mvc.get().uri("/api/v1/service-categories").exchange(), "$[*].name");
    assertThat(publicNames).doesNotContain("Test Camera an ninh");
    List<String> adminNames = json(adminGet(ADMIN_PATH), "$[*].name");
    assertThat(adminNames).contains("Test Camera an ninh");

    assertThat(adminPost(ADMIN_PATH + "/" + id + "/activate"))
        .bodyJson()
        .extractingPath("$.active")
        .isEqualTo(true);
    publicNames = json(mvc.get().uri("/api/v1/service-categories").exchange(), "$[*].name");
    assertThat(publicNames).contains("Test Camera an ninh");
  }

  @Test
  void rejectsDuplicateNamesIgnoringCaseAndAccents() {
    MvcTestResult result = save(mvc.post().uri(ADMIN_PATH), "sua khoa", 1);

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    assertThat(result)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("SERVICE_CATEGORY_NAME_EXISTS");
  }

  @Test
  void validatesInput() {
    MvcTestResult result = save(mvc.post().uri(ADMIN_PATH), " ", -1);

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath("$.fieldErrors")
        .asMap()
        .containsOnlyKeys("name", "displayOrder");
  }

  @Test
  void managementRequiresAdmin() {
    register("customer@example.com", "0911111111", "CUSTOMER");
    String customerToken = accessToken(login("customer@example.com", PASSWORD));

    assertThat(mvc.get().uri(ADMIN_PATH)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(
            mvc.post()
                .uri(ADMIN_PATH)
                .header(HttpHeaders.AUTHORIZATION, bearer(customerToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test X\",\"displayOrder\":1}"))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  private MvcTestResult save(
      org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder request,
      String name,
      int displayOrder) {
    return request
        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
        .contentType(MediaType.APPLICATION_JSON)
        .content(
            """
            {"name":"%s","description":"Mô tả","displayOrder":%d}
            """
                .formatted(name, displayOrder))
        .exchange();
  }

  private MvcTestResult adminPost(String uri) {
    return mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)).exchange();
  }

  private MvcTestResult adminGet(String uri) {
    return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)).exchange();
  }
}
