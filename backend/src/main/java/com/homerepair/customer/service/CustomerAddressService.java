package com.homerepair.customer.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.customer.dto.AddressRequest;
import com.homerepair.customer.dto.AddressResponse;
import com.homerepair.customer.entity.CustomerAddress;
import com.homerepair.customer.repository.CustomerAddressRepository;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.validation.ContactNormalizer;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerAddressService {
  private final CustomerAccountAccess accounts;
  private final CustomerAddressRepository addresses;
  private final VietnameseLocations locations;

  public CustomerAddressService(
      CustomerAccountAccess accounts,
      CustomerAddressRepository addresses,
      VietnameseLocations locations) {
    this.accounts = accounts;
    this.addresses = addresses;
    this.locations = locations;
  }

  @Transactional(readOnly = true)
  public List<AddressResponse> list(AuthenticatedUser principal) {
    var owner = accounts.read(principal);
    return addresses.findAllByOwnerIdOrderById(owner.getId()).stream()
        .map(AddressResponse::from)
        .sorted(Comparator.comparing(AddressResponse::isDefault).reversed())
        .toList();
  }

  @Transactional
  public AddressResponse create(AuthenticatedUser principal, AddressRequest request) {
    var owner = accounts.lock(principal);
    var address = new CustomerAddress(owner);
    apply(address, request);
    address.setDefault(!addresses.existsByOwnerId(owner.getId()));
    return AddressResponse.from(addresses.save(address));
  }

  @Transactional
  public AddressResponse update(AuthenticatedUser principal, Long id, AddressRequest request) {
    accounts.lock(principal);
    var address = ownedAddress(id, principal.id());
    apply(address, request);
    return AddressResponse.from(address);
  }

  @Transactional
  public void delete(AuthenticatedUser principal, Long id) {
    accounts.lock(principal);
    var address = ownedAddress(id, principal.id());
    addresses.delete(address);
    if (address.isDefault()) {
      addresses.flush();
      addresses
          .findFirstByOwnerIdOrderById(principal.id())
          .ifPresent(replacement -> replacement.setDefault(true));
    }
  }

  @Transactional
  public AddressResponse setDefault(AuthenticatedUser principal, Long id) {
    accounts.lock(principal);
    var address = ownedAddress(id, principal.id());
    if (!address.isDefault()) {
      addresses
          .findByOwnerIdAndDefaultMarkerIsNotNull(principal.id())
          .ifPresent(current -> current.setDefault(false));
      addresses.flush();
      address.setDefault(true);
    }
    return AddressResponse.from(address);
  }

  private CustomerAddress ownedAddress(Long id, Long userId) {
    return addresses
        .findByIdAndOwnerId(id, userId)
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private void apply(CustomerAddress address, AddressRequest request) {
    var location = locations.resolve(request.provinceCode(), request.wardCode());
    address.update(
        request.label(),
        ContactNormalizer.normalizeFullName(request.contactName()),
        ContactNormalizer.normalizePhoneNumber(request.contactPhone()),
        location.province().code(),
        location.province().name(),
        location.ward().code(),
        location.ward().name(),
        request.streetAddress().strip(),
        request.notes() == null || request.notes().isBlank() ? null : request.notes().strip(),
        request.latitude(),
        request.longitude());
  }
}
