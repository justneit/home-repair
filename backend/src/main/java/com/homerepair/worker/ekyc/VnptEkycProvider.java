package com.homerepair.worker.ekyc;

import com.homerepair.storage.FileKind;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * VNPT eKYC: three uploads, then OCR of both card sides, card liveness, face comparison and face
 * liveness. File names sent to VNPT are fixed, and responses are never logged, only their "IDG-..."
 * codes.
 *
 * @see <a href="https://ekyc.vnpt.vn/admin-dashboard/vi/documents/api">API (login required)</a>
 */
class VnptEkycProvider implements EkycProvider {
  private static final Logger log = LoggerFactory.getLogger(VnptEkycProvider.class);
  private static final JsonMapper JSON = JsonMapper.shared();
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
  private static final double MIN_CONFIDENCE = 0.8;
  private static final String SUCCESS = "IDG-00000000";
  private static final Pattern CODE = Pattern.compile("IDG-\\d{1,12}");
  private static final Set<String> RAISED = Set.of("yes", "true", "1", "fake");

  private final RestClient http;

  VnptEkycProvider(EkycProperties properties) {
    this(properties, RestClient.builder().requestFactory(requestFactory(properties)));
  }

  /** For tests: the builder already carries its request factory. */
  VnptEkycProvider(EkycProperties properties, RestClient.Builder builder) {
    var vnpt = properties.vnpt();
    this.http =
        builder
            .baseUrl(vnpt.baseUrl())
            .defaultHeader("Token-id", vnpt.tokenId())
            .defaultHeader("Token-key", vnpt.tokenKey())
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + vnpt.accessToken())
            // The value the documentation prescribes for server-side callers.
            .defaultHeader("mac-address", "TEST1")
            .build();
  }

  private static JdkClientHttpRequestFactory requestFactory(EkycProperties properties) {
    var jdk = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    var factory = new JdkClientHttpRequestFactory(jdk);
    factory.setReadTimeout(properties.timeout());
    return factory;
  }

  @Override
  public Evidence check(Request request) {
    String front = upload(request.idCardFront(), "front");
    String back = upload(request.idCardBack(), "back");
    String face = upload(request.facePhoto(), "face");
    // Same shape as the documented example: <uuid>-<milliseconds>.
    String session = UUID.randomUUID() + "-" + System.currentTimeMillis();

    JsonNode ocr =
        call(
            "/ai/v1/ocr/id",
            session,
            Map.of("img_front", front, "img_back", back, "crop_param", "0,0"));
    JsonNode card =
        call("/ai/v1/card/liveness", session, Map.of("img", front, "crop_param", "0,0"));
    JsonNode comparison =
        call("/ai/v1/face/compare", session, Map.of("img_front", front, "img_face", face));
    JsonNode liveness = call("/ai/v1/face/liveness", session, Map.of("img", face));

    if (Stream.of(ocr, card, comparison, liveness).allMatch(JsonNode::isMissingNode)) {
      // Rather a wrong request or account than four unusable images: do not blame the worker.
      throw new EkycProviderException("VNPT eKYC refused every request", false);
    }
    return new Evidence(
        card(ocr),
        "OK".equalsIgnoreCase(text(ocr, "msg_back")),
        new Authenticity(genuine(card), suspicious(ocr), anyNo(ocr.path("match_front_back"))),
        face(liveness, comparison));
  }

  /** Returns the hash that identifies the file in the other requests. */
  private String upload(Media media, String name) {
    FileKind kind = media.kind();
    var headers = new HttpHeaders();
    headers.setContentType(MediaType.parseMediaType(kind.contentType()));
    var file =
        new ByteArrayResource(media.content()) {
          @Override
          public String getFilename() {
            return name + "." + kind.extension();
          }
        };
    var body = new LinkedMultiValueMap<String, Object>();
    body.add("file", new HttpEntity<>(file, headers));
    body.add("title", name);
    body.add("description", "ekyc");
    String hash =
        text(post("/file-service/v1/addFile", MediaType.MULTIPART_FORM_DATA, body), "hash");
    if (hash == null) throw new EkycProviderException("VNPT eKYC refused an upload", false);
    return hash;
  }

  private JsonNode call(String path, String session, Map<String, String> images) {
    var body = new HashMap<String, Object>(images);
    body.put("client_session", session);
    body.put("token", UUID.randomUUID().toString().replace("-", ""));
    return post(path, MediaType.APPLICATION_JSON, body);
  }

  /** The "object" of the response; a missing node if VNPT refused the content of the request. */
  private JsonNode post(String path, MediaType type, Object body) {
    JsonNode response;
    try {
      response =
          http.post()
              .uri(path)
              .contentType(type)
              .accept(MediaType.APPLICATION_JSON)
              .body(body)
              .exchange((request, answer) -> {
                HttpStatusCode status = answer.getStatusCode();
                int code = status.value();
                boolean outage = code == 429 || status.is5xxServerError();
                // Other 4xx responses carry the documented error body about the image.
                if (outage || code == 401 || code == 403 || code == 404) {
                  throw new EkycProviderException(
                      "VNPT eKYC answered HTTP " + code + " for " + path + hint(code), outage);
                }
                return parse(answer.getBody().readAllBytes(), status.is2xxSuccessful(), path);
              });
    } catch (RestClientException ex) {
      // The cause may quote the response, which can contain personal data.
      throw new EkycProviderException(
          "VNPT eKYC request failed for " + path + ": " + ex.getClass().getSimpleName(), true);
    }
    String message = text(response, "message");
    if (SUCCESS.equals(message)) return response.path("object");
    log.warn(
        "VNPT eKYC refused {}: {}",
        path,
        message != null && CODE.matcher(message).matches() ? message : "unknown code");
    return response.path("no-result");
  }

  /** VNPT answers HTTP 404 for an unknown token id. */
  private static String hint(int status) {
    return switch (status) {
      case 401 -> " (access token expired or wrong?)";
      case 404 -> " (token id wrong?)";
      default -> "";
    };
  }

  /** Error responses of VNPT may lack a content type, so the body is always read as JSON. */
  private static JsonNode parse(byte[] body, boolean successful, String path) {
    try {
      JsonNode json = JSON.readTree(body);
      if (json != null && json.isObject()) return json;
    } catch (JacksonException ex) {
      // Handled below; the exception may quote the body.
    }
    if (successful) {
      throw new EkycProviderException("VNPT eKYC sent an unreadable response for " + path, true);
    }
    return JSON.createObjectNode();
  }

  private static IdCard card(JsonNode ocr) {
    String type = text(ocr, "card_type");
    // Passports and driving licences are read too, but the form asks for the identity card.
    if (!"OK".equalsIgnoreCase(text(ocr, "msg"))
        || type == null
        || !EkycEvaluator.normalize(type).contains("CAN CUOC")) {
      return null;
    }
    String expiry = text(ocr, "valid_date");
    if (expiry == null) expiry = text(ocr, "expiry_date");
    return new IdCard(
        text(ocr, "id"),
        text(ocr, "name"),
        date(text(ocr, "birth_day")),
        date(expiry),
        expiry != null && EkycEvaluator.normalize(expiry).contains("KHONG THOI HAN"),
        lowConfidence(ocr));
  }

  private static boolean lowConfidence(JsonNode ocr) {
    // id_probs is a string that contains a list: "[1.0, 0.99, ...]".
    String digits = text(ocr, "id_probs");
    Stream<String> probabilities =
        digits == null
            ? Stream.empty()
            : Stream.of(digits.replaceAll("[\\[\\]\\s]", "").split(","));
    return Stream.concat(
            probabilities.map(VnptEkycProvider::number),
            Stream.of(number(text(ocr, "name_prob")), number(text(ocr, "birth_day_prob"))))
        .anyMatch(value -> value != null && value.doubleValue() < MIN_CONFIDENCE);
  }

  /** Only an explicit success without any warning counts as genuine. */
  private static Boolean genuine(JsonNode card) {
    if (raised(card, "fake_liveness", "fake_print_photo", "face_swapping")) return false;
    return success(card);
  }

  private static boolean suspicious(JsonNode ocr) {
    return raised(
            ocr,
            "id_fake_warning",
            "name_fake_warning",
            "dob_fake_warning",
            "address_fake_warning",
            "dupplication_warning")
        || Stream.of("checking_result_front", "checking_result_back")
            .anyMatch(side ->
                raised(
                    ocr.path(side),
                    "corner_cut_result",
                    "edited_result",
                    "recaptured_result",
                    "check_photocopied_result"))
        || "no".equalsIgnoreCase(text(ocr.path("tampering"), "is_legal"))
        || anyNo(ocr.path("match_qr"));
  }

  private static Face face(JsonNode liveness, JsonNode comparison) {
    Boolean live = success(liveness);
    boolean blurred = raised(liveness, "blur_face");
    // VNPT also answers "failure" for a blurred photo, which says nothing about the person.
    if (Boolean.FALSE.equals(live) && blurred) live = null;
    boolean severalFaces = raised(liveness.path("multiple_faces_details"), "multiple_face_1");
    boolean eyesClosed = "no".equalsIgnoreCase(text(liveness, "is_eye_open"));
    String result = text(comparison, "msg");
    Boolean match =
        "MATCH".equalsIgnoreCase(result)
            ? Boolean.TRUE
            : "NOMATCH".equalsIgnoreCase(result) ? Boolean.FALSE : null;
    return new Face(
        live, blurred || severalFaces || eyesClosed, match, percentage(text(comparison, "prob")));
  }

  private static Boolean success(JsonNode result) {
    String liveness = text(result, "liveness");
    if ("success".equalsIgnoreCase(liveness)) return true;
    return "failure".equalsIgnoreCase(liveness) ? false : null;
  }

  private static boolean raised(JsonNode node, String... keys) {
    return Stream.of(keys)
        .map(key -> text(node, key))
        .anyMatch(value -> value != null && RAISED.contains(value.toLowerCase(Locale.ROOT)));
  }

  private static boolean anyNo(JsonNode matches) {
    return matches.valueStream().anyMatch(value -> "no".equalsIgnoreCase(value.asString("")));
  }

  /** Text, number or boolean as text; null if absent, empty or the placeholder "-". */
  private static String text(JsonNode node, String key) {
    String value = node.path(key).asString("").trim();
    return value.isEmpty() || value.equals("-") ? null : value;
  }

  private static LocalDate date(String value) {
    if (value == null) return null;
    try {
      return LocalDate.parse(value.replace('-', '/'), DATE);
    } catch (DateTimeException ex) {
      return null;
    }
  }

  private static BigDecimal percentage(String value) {
    BigDecimal number = number(value);
    return number == null || number.signum() < 0 || number.compareTo(BigDecimal.valueOf(100)) > 0
        ? null
        : number.setScale(2, RoundingMode.HALF_UP);
  }

  private static BigDecimal number(String value) {
    try {
      return value == null || value.isEmpty() ? null : new BigDecimal(value);
    } catch (NumberFormatException ex) {
      return null;
    }
  }
}
