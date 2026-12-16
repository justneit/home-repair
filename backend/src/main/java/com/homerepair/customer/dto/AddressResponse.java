package com.homerepair.customer.dto;

import com.homerepair.customer.entity.AddressLabel;
import com.homerepair.customer.entity.CustomerAddress;

public record AddressResponse(
    Long id,
    AddressLabel label,
    String contactName,
    String contactPhone,
    String provinceCode,
    String provinceName,
    String wardCode,
    String wardName,
    String streetAddress,
    String notes,
    Double latitude,
    Double longitude,
    boolean isDefault) {

  public static AddressResponse from(CustomerAddress address) {
    return new AddressResponse(
        address.getId(),
        address.getLabel(),
        address.getContactName(),
        address.getContactPhone(),
        address.getProvinceCode(),
        address.getProvinceName(),
        address.getWardCode(),
        address.getWardName(),
        address.getStreetAddress(),
        address.getNotes(),
        address.getLatitude(),
        address.getLongitude(),
        address.isDefault());
  }
}
