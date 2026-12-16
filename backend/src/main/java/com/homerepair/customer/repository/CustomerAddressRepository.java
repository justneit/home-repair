package com.homerepair.customer.repository;

import com.homerepair.customer.entity.CustomerAddress;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, Long> {
  List<CustomerAddress> findAllByOwnerIdOrderById(Long userId);

  Optional<CustomerAddress> findByIdAndOwnerId(Long id, Long userId);

  Optional<CustomerAddress> findFirstByOwnerIdOrderById(Long userId);

  Optional<CustomerAddress> findByOwnerIdAndDefaultMarkerIsNotNull(Long userId);

  boolean existsByOwnerId(Long userId);
}
