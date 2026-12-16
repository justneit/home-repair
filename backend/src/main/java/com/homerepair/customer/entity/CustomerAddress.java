package com.homerepair.customer.entity;

import com.homerepair.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "customer_addresses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerAddress {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, updatable = false)
  private User owner;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private AddressLabel label;

  @Column(nullable = false, length = 100)
  private String contactName;

  @Column(nullable = false, length = 20)
  private String contactPhone;

  @Column(nullable = false, length = 2)
  private String provinceCode;

  @Column(nullable = false, length = 100)
  private String provinceName;

  @Column(nullable = false, length = 5)
  private String wardCode;

  @Column(nullable = false, length = 100)
  private String wardName;

  @Column(nullable = false, length = 255)
  private String streetAddress;

  @Column(length = 500)
  private String notes;

  private Double latitude;
  private Double longitude;

  // MySQL permits multiple NULLs in the unique (user_id, default_marker) index.
  @Getter(AccessLevel.NONE)
  private Byte defaultMarker;

  public CustomerAddress(User owner) {
    this.owner = owner;
  }

  public void update(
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
      Double longitude) {
    this.label = label;
    this.contactName = contactName;
    this.contactPhone = contactPhone;
    this.provinceCode = provinceCode;
    this.provinceName = provinceName;
    this.wardCode = wardCode;
    this.wardName = wardName;
    this.streetAddress = streetAddress;
    this.notes = notes;
    this.latitude = latitude;
    this.longitude = longitude;
  }

  public boolean isDefault() {
    return defaultMarker != null;
  }

  public void setDefault(boolean isDefault) {
    defaultMarker = isDefault ? (byte) 1 : null;
  }
}
