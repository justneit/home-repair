package com.homerepair.worker.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.customer.service.VietnameseLocations;
import com.homerepair.customer.service.VietnameseLocations.Location;
import com.homerepair.worker.dto.WorkerProfiles.ServiceArea;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.entity.WorkerServiceArea;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class WorkerServiceAreas {
  private final VietnameseLocations locations;

  public WorkerServiceAreas(VietnameseLocations locations) {
    this.locations = locations;
  }

  void validate(WorkerServiceArea area) {
    resolve(area)
        .orElseThrow(() ->
            new ApiException(
                ErrorCode.VALIDATION_ERROR,
                Map.of("areas", "Chọn phường, xã thuộc tỉnh hoặc thành phố đã chọn.")));
  }

  public List<ServiceArea> list(WorkerProfile profile, WorkerVerificationApplication application) {
    if (profile.getServiceAreas().isEmpty()) {
      return application == null
          ? List.of()
          : application.getServiceAreas().stream()
              .map(name -> new ServiceArea(null, null, name))
              .toList();
    }
    return profile.getServiceAreas().stream()
        .map(this::resolve)
        .flatMap(Optional::stream)
        .sorted(Comparator.comparing(ServiceArea::name))
        .toList();
  }

  private Optional<ServiceArea> resolve(WorkerServiceArea area) {
    return locations.provinces().stream()
        .filter(province -> province.code().equals(area.provinceCode()))
        .findFirst()
        .flatMap(province -> {
          if (area.wardCode().isEmpty()) {
            return Optional.of(new ServiceArea(province.code(), null, province.name()));
          }
          return locations.wards(province.code()).stream()
              .filter(ward -> ward.code().equals(area.wardCode()))
              .findFirst()
              .map(Location::name)
              .map(name ->
                  new ServiceArea(province.code(), area.wardCode(), name + ", " + province.name()));
        });
  }
}
