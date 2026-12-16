package com.homerepair.worker.dto;

import com.homerepair.user.validation.VietnamesePhoneNumber;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.enums.WorkerAvailability;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public final class WorkerProfiles {
  private WorkerProfiles() {}

  public record ContactUpdate(
      @NotBlank @Size(max = 40) @VietnamesePhoneNumber String phoneNumber) {}

  public record IntroductionUpdate(@NotBlank @Size(max = 2000) String introduction) {}

  public record AreaSelection(
      @NotNull @Pattern(regexp = "[0-9]{2}") String provinceCode,
      @Pattern(regexp = "[0-9]{5}") String wardCode) {}

  public record AreasUpdate(
      @NotNull @Size(min = 1, max = 10) List<@NotNull @Valid AreaSelection> areas) {}

  public record AvailabilityUpdate(@NotNull WorkerAvailability availability) {}

  public record PortfolioUpdate(
      @Size(max = 100) String title, @Size(max = 1000) String description) {}

  public record PortfolioItem(Long id, String title, String description) {}

  public record ServiceArea(String provinceCode, String wardCode, String name) {}

  public record PrivateProfile(
      Long id,
      String fullName,
      String email,
      String phoneNumber,
      LocalDate dateOfBirth,
      String residentialAddress,
      VerificationStatus verificationStatus,
      VerificationStatus latestApplicationStatus,
      WorkerAvailability availability,
      String introduction,
      Integer yearsOfExperience,
      List<CategorySummary> serviceCategories,
      List<ServiceArea> serviceAreas,
      Long profilePhotoDocumentId,
      List<PortfolioItem> portfolio) {}

  public record PublicProfile(
      Long id,
      String displayName,
      VerificationStatus verificationStatus,
      WorkerAvailability availability,
      boolean hasProfilePhoto,
      String introduction,
      int yearsOfExperience,
      List<PublicCategory> serviceCategories,
      List<String> serviceAreas,
      List<PortfolioItem> portfolio) {}

  public record PublicCategory(Long id, String name) {}
}
