package com.homerepair.worker.dto;

import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploaded parts of an application. For a resubmission, a missing required file means "keep the
 * file of the previous application", and missing certificates keep the previous certificates.
 */
public record ApplicationFiles(
    MultipartFile profilePhoto,
    MultipartFile idCardFront,
    MultipartFile idCardBack,
    MultipartFile portrait,
    List<MultipartFile> certificates) {

  public ApplicationFiles {
    certificates =
        certificates == null
            ? List.of()
            : certificates.stream().filter(file -> file != null && !file.isEmpty()).toList();
  }
}
