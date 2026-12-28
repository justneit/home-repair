package com.homerepair.worker.ekyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.homerepair.storage.FileKind;
import com.homerepair.worker.ekyc.EkycProperties.Vnpt;
import com.homerepair.worker.ekyc.EkycProvider.Declared;
import com.homerepair.worker.ekyc.EkycProvider.Media;
import java.time.LocalDate;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

/** Uses the response formats documented by VNPT; no request leaves the machine. */
class VnptEkycProviderTest {
  private static final String BASE = "https://vnpt.test";
  private static final String OCR =
      """
      {"msg":"OK","msg_back":"OK","card_type":"CĂN CƯỚC","type_id":6,"back_type_id":6,
       "id":"001090000001","id_probs":"[1.0, 0.99999, 1.0]","name":"TRẦN VĂN THỌ",
       "name_prob":0.9999,"birth_day":"20/05/1990","birth_day_prob":0.9998,
       "valid_date":"20/05/2030","name_fake_warning":"real","id_fake_warning":"no",
       "dob_fake_warning":false,"checking_result_front":{"edited_result":"0"},
       "match_front_back":{"match_id":"yes","match_name":"yes"},"match_qr":{"match_id_qr":"yes"}}
      """;
  private static final String REAL_CARD =
      "{\"liveness\":\"success\",\"fake_liveness\":false,\"fake_print_photo\":false}";
  private static final String MATCH = "{\"msg\":\"MATCH\",\"prob\":97.256}";
  private static final String LIVE =
      """
      {"liveness":"success","blur_face":"no","is_eye_open":"yes",
       "multiple_faces_details":{"multiple_face_1":false}}
      """;

  private final RestClient.Builder builder = RestClient.builder();
  private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
  private final VnptEkycProvider provider =
      new VnptEkycProvider(
          properties("vnpt", new Vnpt(BASE, "my-id", "my-key", "bearer my-access")), builder);

  @Test
  void uploadsTheImagesAndReadsAllResults() {
    server
        .expect(requestTo(BASE + "/file-service/v1/addFile"))
        .andExpect(header("Token-id", "my-id"))
        .andExpect(header("Token-key", "my-key"))
        .andExpect(header("Authorization", "Bearer my-access"))
        .andExpect(
            content().string(Matchers.containsString("name=\"file\"; filename=\"front.jpg\"")))
        .andRespond(ok("{\"hash\":\"hash-front\"}"));
    expectUpload("hash-back");
    expectUpload("hash-face");
    server
        .expect(requestTo(BASE + "/ai/v1/ocr/id"))
        .andExpect(header("mac-address", "TEST1"))
        .andExpect(jsonPath("$.img_front").value("hash-front"))
        .andExpect(jsonPath("$.img_back").value("hash-back"))
        .andExpect(jsonPath("$.client_session").isNotEmpty())
        .andExpect(jsonPath("$.token").value(Matchers.matchesPattern("[0-9a-f]{32}")))
        .andExpect(content().string(Matchers.not(Matchers.containsString("Declared Name"))))
        .andRespond(ok(OCR));
    server
        .expect(requestTo(BASE + "/ai/v1/card/liveness"))
        .andExpect(jsonPath("$.img").value("hash-front"))
        .andRespond(ok(REAL_CARD));
    server
        .expect(requestTo(BASE + "/ai/v1/face/compare"))
        .andExpect(jsonPath("$.img_front").value("hash-front"))
        .andExpect(jsonPath("$.img_face").value("hash-face"))
        .andRespond(ok(MATCH));
    server
        .expect(requestTo(BASE + "/ai/v1/face/liveness"))
        .andExpect(jsonPath("$.img").value("hash-face"))
        .andRespond(ok(LIVE));

    var evidence = provider.check(request());

    server.verify();
    assertThat(evidence.front())
        .isEqualTo(
            new EkycProvider.IdCard(
                "001090000001",
                "TRẦN VĂN THỌ",
                LocalDate.of(1990, 5, 20),
                LocalDate.of(2030, 5, 20),
                false,
                false));
    assertThat(evidence.backRecognized()).isTrue();
    assertThat(evidence.card()).isEqualTo(new EkycProvider.Authenticity(true, false, false));
    assertThat(evidence.face().live()).isTrue();
    assertThat(evidence.face().needsReview()).isFalse();
    assertThat(evidence.face().match()).isTrue();
    assertThat(evidence.face().similarity()).isEqualByComparingTo("97.26");
  }

  @Test
  void reportsWarnings() {
    var evidence =
        check(
            ok(
                OCR.replace("\"edited_result\":\"0\"", "\"edited_result\":\"1\"")
                    .replace("\"match_name\":\"yes\"", "\"match_name\":\"no\"")
                    .replace("0.99999,", "0.42,")
                    .replace("20/05/2030", "Không thời hạn")),
            ok(REAL_CARD.replace("\"fake_print_photo\":false", "\"fake_print_photo\":true")),
            ok("{\"msg\":\"NOMATCH\",\"prob\":58.26}"),
            ok(LIVE.replace("success", "failure")));

    assertThat(evidence.front().lowConfidence()).isTrue();
    assertThat(evidence.front().noExpiry()).isTrue();
    assertThat(evidence.card()).isEqualTo(new EkycProvider.Authenticity(false, true, true));
    assertThat(evidence.face().live()).isFalse();
    assertThat(evidence.face().match()).isFalse();
  }

  @Test
  void unusableImagesAndUnknownValuesNeverPass() {
    var refused =
        withStatus(HttpStatus.BAD_REQUEST) // without a content type, as VNPT really does
            .body("{\"status\":\"Bad request\",\"message\":\"IDG-00010102\",\"errors\":[\"x\"]}");
    var evidence =
        check(
            refused,
            ok("{\"liveness\":\"something new\"}"),
            refused,
            ok(LIVE.replace("success", "failure").replace("\"no\"", "\"yes\"")));

    assertThat(evidence.front()).isNull();
    assertThat(evidence.backRecognized()).isFalse();
    assertThat(evidence.card().genuine()).isNull();
    assertThat(evidence.face().live()).as("blurred, not fake").isNull();
    assertThat(evidence.face().match()).isNull();

    var licence = check(ok(OCR.replace("CĂN CƯỚC", "GIẤY PHÉP LÁI XE")), refused, refused, refused);
    assertThat(licence.front()).as("not an identity card").isNull();

    assertThatThrownBy(() -> check(refused, refused, refused, refused))
        .isInstanceOfSatisfying(
            EkycProviderException.class, ex -> assertThat(ex.retryable()).isFalse());
  }

  @Test
  void retriesOutagesButNotAnExpiredToken() {
    server
        .expect(requestTo(BASE + "/file-service/v1/addFile"))
        .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
    server
        .expect(requestTo(BASE + "/file-service/v1/addFile"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    server
        .expect(requestTo(BASE + "/file-service/v1/addFile"))
        .andRespond(withStatus(HttpStatus.NOT_FOUND));
    server
        .expect(requestTo(BASE + "/file-service/v1/addFile"))
        .andRespond(withSuccess("<html>", MediaType.TEXT_HTML));

    assertThatThrownBy(() -> provider.check(request()))
        .isInstanceOfSatisfying(
            EkycProviderException.class, ex -> assertThat(ex.retryable()).isTrue());
    assertThatThrownBy(() -> provider.check(request()))
        .hasMessageContaining("access token expired")
        .hasMessageNotContaining("my-access")
        .isInstanceOfSatisfying(
            EkycProviderException.class, ex -> assertThat(ex.retryable()).isFalse());
    assertThatThrownBy(() -> provider.check(request()))
        .hasMessageContaining("token id wrong")
        .isInstanceOfSatisfying(
            EkycProviderException.class, ex -> assertThat(ex.retryable()).isFalse());
    assertThatThrownBy(() -> provider.check(request()))
        .hasMessageContaining("unreadable response")
        .isInstanceOfSatisfying(
            EkycProviderException.class, ex -> assertThat(ex.retryable()).isTrue());
  }

  @Test
  void selectsVnptOnlyWithCompleteCredentials() {
    assertThat(properties("auto", null).provider()).isEqualTo(EkycProperties.Provider.OFF);
    var complete = properties("auto", new Vnpt(null, "my-id", "my-key", "my-access"));
    assertThat(complete.provider()).isEqualTo(EkycProperties.Provider.VNPT);
    assertThat(complete.toString()).doesNotContain("my-");
    assertThatThrownBy(() -> properties("auto", new Vnpt(null, "my-id", "", "")))
        .hasMessageContaining("VNPT_EKYC_TOKEN_KEY");
  }

  private static EkycProperties properties(String mode, Vnpt vnpt) {
    return new EkycProperties(mode, false, null, vnpt, "x".repeat(32), null, 0, 0);
  }

  private EkycProvider.Evidence check(
      ResponseCreator ocr, ResponseCreator card, ResponseCreator compare, ResponseCreator live) {
    server.reset();
    for (int i = 0; i < 3; i++) expectUpload("hash");
    server.expect(requestTo(BASE + "/ai/v1/ocr/id")).andRespond(ocr);
    server.expect(requestTo(BASE + "/ai/v1/card/liveness")).andRespond(card);
    server.expect(requestTo(BASE + "/ai/v1/face/compare")).andRespond(compare);
    server.expect(requestTo(BASE + "/ai/v1/face/liveness")).andRespond(live);
    return provider.check(request());
  }

  private void expectUpload(String hash) {
    server
        .expect(requestTo(BASE + "/file-service/v1/addFile"))
        .andRespond(ok("{\"hash\":\"" + hash + "\"}"));
  }

  private static ResponseCreator ok(String object) {
    return withSuccess(
        "{\"message\":\"IDG-00000000\",\"object\":" + object + "}", MediaType.APPLICATION_JSON);
  }

  private static EkycProvider.Request request() {
    var image = new Media(new byte[] {1}, FileKind.JPEG);
    return new EkycProvider.Request(
        new Declared(1, "Declared Name", LocalDate.of(1990, 5, 20)), image, image, image);
  }
}
