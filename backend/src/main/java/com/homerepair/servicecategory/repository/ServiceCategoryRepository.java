package com.homerepair.servicecategory.repository;

import com.homerepair.servicecategory.entity.ServiceCategory;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceCategoryRepository extends JpaRepository<ServiceCategory, Long> {

  List<ServiceCategory> findByActiveTrueOrderByDisplayOrderAscNameAsc();

  List<ServiceCategory> findAllByOrderByDisplayOrderAscNameAsc();

  /** Name comparison follows the column collation (case- and accent-insensitive). */
  Optional<ServiceCategory> findByName(String name);
}
