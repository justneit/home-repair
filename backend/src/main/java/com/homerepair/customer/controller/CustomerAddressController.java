package com.homerepair.customer.controller;

import com.homerepair.customer.dto.AddressRequest;
import com.homerepair.customer.dto.AddressResponse;
import com.homerepair.customer.service.CustomerAddressService;
import com.homerepair.customer.service.VietnameseLocations;
import com.homerepair.customer.service.VietnameseLocations.Location;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer")
@SecurityRequirement(name = "bearerAuth")
public class CustomerAddressController {
  private final CustomerAddressService addresses;
  private final VietnameseLocations locations;

  public CustomerAddressController(
      CustomerAddressService addresses, VietnameseLocations locations) {
    this.addresses = addresses;
    this.locations = locations;
  }

  @GetMapping("/addresses")
  public List<AddressResponse> list(@AuthenticationPrincipal AuthenticatedUser principal) {
    return addresses.list(principal);
  }

  @PostMapping("/addresses")
  @ResponseStatus(HttpStatus.CREATED)
  public AddressResponse create(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody AddressRequest request) {
    return addresses.create(principal, request);
  }

  @PutMapping("/addresses/{id}")
  public AddressResponse update(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody AddressRequest request) {
    return addresses.update(principal, id, request);
  }

  @DeleteMapping("/addresses/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    addresses.delete(principal, id);
  }

  @PutMapping("/addresses/{id}/default")
  public AddressResponse setDefault(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return addresses.setDefault(principal, id);
  }

  @GetMapping("/locations/provinces")
  public List<Location> provinces() {
    return locations.provinces();
  }

  @GetMapping("/locations/provinces/{provinceCode}/wards/{wardCode}/streets")
  public List<String> streets(@PathVariable String provinceCode, @PathVariable String wardCode) {
    return locations.streets(provinceCode, wardCode);
  }

  @GetMapping("/locations/provinces/{provinceCode}/wards")
  public List<Location> wards(@PathVariable String provinceCode) {
    return locations.wards(provinceCode);
  }
}
