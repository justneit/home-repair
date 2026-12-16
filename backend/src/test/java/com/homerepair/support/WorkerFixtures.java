package com.homerepair.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Synthetic upload fixtures. Every "identity document" is a generated placeholder image labelled as
 * sample data; no real personal documents are used in tests.
 */
public final class WorkerFixtures {

  private WorkerFixtures() {}

  public static byte[] image(String format, String label) {
    BufferedImage image = new BufferedImage(480, 300, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.setColor(new Color(0xE8EEF7));
    g.fillRect(0, 0, 480, 300);
    g.setColor(Color.DARK_GRAY);
    g.drawString("SAMPLE / DU LIEU MAU - " + label, 20, 150);
    g.dispose();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try {
      ImageIO.write(image, format, out);
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
    return out.toByteArray();
  }

  public static MockMultipartFile png(String part) {
    return new MockMultipartFile(part, part + ".png", "image/png", image("png", part));
  }

  public static MockMultipartFile jpeg(String part) {
    return new MockMultipartFile(part, part + ".jpg", "image/jpeg", image("jpg", part));
  }

  public static MockMultipartFile pdf(String part) {
    byte[] content =
        "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    return new MockMultipartFile(part, "certificate.pdf", "application/pdf", content);
  }

  /** Text pretending to be an image: correct name and Content-Type, wrong content. */
  public static MockMultipartFile fakeImage(String part) {
    return new MockMultipartFile(
        part, part + ".jpg", "image/jpeg", "<script>alert(1)</script>".getBytes());
  }

  public static MockMultipartFile jsonPart(String part, String json) {
    return new MockMultipartFile(
        part, "", "application/json", json.getBytes(StandardCharsets.UTF_8));
  }

  public static String registrationJson(String email, String phone, long categoryId) {
    return registrationJson(email, phone, categoryId, "1990-05-20", true);
  }

  public static String registrationJson(
      String email, String phone, long categoryId, String dateOfBirth, boolean consent) {
    return """
    {"fullName":"Tran Van Tho","email":"%s","phoneNumber":"%s","password":"%s",
     "serviceCategoryIds":[%d],"yearsOfExperience":5,
     "introduction":"Tôi có nhiều năm kinh nghiệm sửa chữa điện nước dân dụng.",
     "serviceAreas":["Quận 1"," quận 1 ","Quận 3"],"dateOfBirth":"%s",
     "residentialAddress":"12 Nguyễn Trãi, Quận 1, TP. Hồ Chí Minh",
     "identityDocumentConsent":%s}
    """
        .formatted(
            email, phone, AbstractIntegrationTest.PASSWORD, categoryId, dateOfBirth, consent);
  }

  public static String applicationJson(String fullName, long categoryId) {
    return """
    {"fullName":"%s","serviceCategoryIds":[%d],"yearsOfExperience":7,
     "introduction":"Đã bổ sung thông tin: chuyên sửa chữa máy lạnh và điện gia dụng.",
     "serviceAreas":["Thủ Đức"],"dateOfBirth":"1990-05-20",
     "residentialAddress":"45 Võ Văn Ngân, TP. Thủ Đức, TP. Hồ Chí Minh",
     "identityDocumentConsent":true}
    """
        .formatted(fullName, categoryId);
  }
}
