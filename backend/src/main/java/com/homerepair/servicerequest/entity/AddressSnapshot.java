package com.homerepair.servicerequest.entity;

import com.homerepair.customer.entity.CustomerAddress;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Copy of a saved customer address and its contact, taken when the request is published or edited.
 * Later changes to (or deletion of) the saved address do not affect existing requests.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AddressSnapshot {

  @Column(name = "source_address_id")
  private Long sourceAddressId;

  @Column(name = "contact_name", nullable = false, length = 100)
  private String contactName;

  @Column(name = "contact_phone", nullable = false, length = 20)
  private String contactPhone;

  @Column(name = "province_code", nullable = false, length = 2)
  private String provinceCode;

  @Column(name = "province_name", nullable = false, length = 100)
  private String provinceName;

  @Column(name = "ward_code", nullable = false, length = 5)
  private String wardCode;

  @Column(name = "ward_name", nullable = false, length = 100)
  private String wardName;

  @Column(name = "street_address", nullable = false)
  private String streetAddress;

  @Column(name = "address_notes", length = 500)
  private String notes;

  private Double latitude;
  private Double longitude;

  public static AddressSnapshot of(CustomerAddress address) {
    AddressSnapshot snapshot = new AddressSnapshot();
    snapshot.sourceAddressId = address.getId();
    snapshot.contactName = address.getContactName();
    snapshot.contactPhone = address.getContactPhone();
    snapshot.provinceCode = address.getProvinceCode();
    snapshot.provinceName = address.getProvinceName();
    snapshot.wardCode = address.getWardCode();
    snapshot.wardName = address.getWardName();
    snapshot.streetAddress = address.getStreetAddress();
    snapshot.notes = address.getNotes();
    snapshot.latitude = address.getLatitude();
    snapshot.longitude = address.getLongitude();
    return snapshot;
  }

  /** An independent copy (embeddables must not be shared between entities). */
  public AddressSnapshot copy() {
    AddressSnapshot copy = new AddressSnapshot();
    copy.sourceAddressId = sourceAddressId;
    copy.contactName = contactName;
    copy.contactPhone = contactPhone;
    copy.provinceCode = provinceCode;
    copy.provinceName = provinceName;
    copy.wardCode = wardCode;
    copy.wardName = wardName;
    copy.streetAddress = streetAddress;
    copy.notes = notes;
    copy.latitude = latitude;
    copy.longitude = longitude;
    return copy;
  }
}
