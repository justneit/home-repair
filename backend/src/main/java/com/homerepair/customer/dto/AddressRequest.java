package com.homerepair.customer.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.homerepair.customer.entity.AddressLabel;
import com.homerepair.user.validation.VietnamesePhoneNumber;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressRequest(
    @NotNull AddressLabel label,
    @NotBlank @Size(max = 100) String contactName,
    @NotBlank @Size(max = 40) @VietnamesePhoneNumber String contactPhone,
    @NotNull @Pattern(regexp = "[0-9]{2}") String provinceCode,
    @NotNull @Pattern(regexp = "[0-9]{5}") String wardCode,
    @NotBlank @Size(max = 255) String streetAddress,
    @Size(max = 500) String notes,
    Double latitude,
    Double longitude) {

  @JsonIgnore
  @AssertTrue(message = "Vị trí trên bản đồ không hợp lệ.")
  public boolean isCoordinatesValid() {
    return (latitude == null && longitude == null)
        || (latitude != null
            && longitude != null
            && Math.abs(latitude) <= 90
            && Math.abs(longitude) <= 180);
  }
}
