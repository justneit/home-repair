package com.homerepair.servicecategory.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.servicecategory.dto.ServiceCategoryRequest;
import com.homerepair.servicecategory.dto.ServiceCategoryResponse;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.servicecategory.repository.ServiceCategoryRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServiceCategoryService {

  private final ServiceCategoryRepository repository;

  public ServiceCategoryService(ServiceCategoryRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public List<ServiceCategoryResponse> listActive() {
    return repository.findByActiveTrueOrderByDisplayOrderAscNameAsc().stream()
        .map(ServiceCategoryResponse::from)
        .toList();
  }

  @Transactional(readOnly = true)
  public List<ServiceCategoryResponse> listAll() {
    return repository.findAllByOrderByDisplayOrderAscNameAsc().stream()
        .map(ServiceCategoryResponse::from)
        .toList();
  }

  @Transactional
  public ServiceCategoryResponse create(ServiceCategoryRequest request) {
    ensureNameAvailable(request.name(), null);
    ServiceCategory category =
        ServiceCategory.create(request.name(), request.description(), request.displayOrder());
    return ServiceCategoryResponse.from(saveAndFlush(category));
  }

  @Transactional
  public ServiceCategoryResponse update(Long id, ServiceCategoryRequest request) {
    ServiceCategory category = get(id);
    ensureNameAvailable(request.name(), id);
    category.update(request.name(), request.description(), request.displayOrder());
    return ServiceCategoryResponse.from(saveAndFlush(category));
  }

  @Transactional
  public ServiceCategoryResponse setActive(Long id, boolean active) {
    ServiceCategory category = get(id);
    category.setActive(active);
    return ServiceCategoryResponse.from(category);
  }

  /**
   * Loads the requested categories for a new verification application. Every id must exist and be
   * active.
   */
  @Transactional(readOnly = true)
  public Set<ServiceCategory> requireActive(Collection<Long> ids) {
    Set<Long> unique = new HashSet<>(ids);
    List<ServiceCategory> found = repository.findAllById(unique);
    if (found.size() != unique.size() || found.stream().anyMatch(c -> !c.isActive())) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("serviceCategoryIds", "Unknown or inactive service category"));
    }
    return new HashSet<>(found);
  }

  private ServiceCategory get(Long id) {
    return repository.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private void ensureNameAvailable(String name, Long ownId) {
    repository
        .findByName(name)
        .filter(existing -> !existing.getId().equals(ownId))
        .ifPresent(existing -> {
          throw nameTaken();
        });
  }

  private ServiceCategory saveAndFlush(ServiceCategory category) {
    try {
      return repository.saveAndFlush(category);
    } catch (DataIntegrityViolationException ex) {
      throw nameTaken();
    }
  }

  private static ApiException nameTaken() {
    return new ApiException(
        ErrorCode.SERVICE_CATEGORY_NAME_EXISTS,
        Map.of("name", "A service category with this name already exists"));
  }
}
