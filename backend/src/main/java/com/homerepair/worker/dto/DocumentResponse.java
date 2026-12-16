package com.homerepair.worker.dto;

import com.homerepair.worker.entity.WorkerVerificationDocument;
import com.homerepair.worker.enums.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
    description =
        "Uploaded document metadata. The file itself is only served to its owner and to admins by"
            + " the authenticated document endpoints; there is no public URL.")
public record DocumentResponse(
    @Schema(example = "12") Long id,
    @Schema(example = "ID_CARD_FRONT") DocumentType type,
    @Schema(example = "image/jpeg") String contentType,
    @Schema(example = "523144") long sizeBytes,
    @Schema(example = "cccd-mat-truoc.jpg") String originalFilename) {

  public static DocumentResponse from(WorkerVerificationDocument document) {
    return new DocumentResponse(
        document.getId(),
        document.getDocumentType(),
        document.getContentType(),
        document.getSizeBytes(),
        document.getOriginalFilename());
  }
}
