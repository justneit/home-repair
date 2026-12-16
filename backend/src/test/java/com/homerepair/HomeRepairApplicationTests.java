package com.homerepair;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Context, Flyway migrations and Hibernate schema validation all succeed on the test database. */
class HomeRepairApplicationTests extends AbstractIntegrationTest {

  @Test
  void healthEndpointIsPublic() {
    assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
  }

  @Test
  void nonHealthActuatorEndpointsAreNotExposed() {
    assertThat(mvc.get().uri("/actuator/env")).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void apiDocsAreDisabledOutsideDevProfile() {
    assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(HttpStatus.NOT_FOUND);
  }
}
