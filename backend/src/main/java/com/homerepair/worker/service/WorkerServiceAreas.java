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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class WorkerServiceAreas {
  private final VietnameseLocations locations;
  private final Map<String, WorkerServiceArea> codesByName = new LinkedHashMap<>();

  public WorkerServiceAreas(VietnameseLocations locations) {
    this.locations = locations;
    for (Location province : locations.provinces()) {
      codesByName.put(province.name(), new WorkerServiceArea(province.code(), ""));
      for (Location ward : locations.wards(province.code())) {
        codesByName.put(
            ward.name() + ", " + province.name(),
            new WorkerServiceArea(province.code(), ward.code()));
      }
    }
  }

  public List<ServiceArea> catalogue() {
    return codesByName.entrySet().stream()
        .map(entry ->
            new ServiceArea(
                entry.getValue().provinceCode(),
                entry.getValue().wardCode().isEmpty() ? null : entry.getValue().wardCode(),
                entry.getKey()))
        .toList();
  }

  /** Only exact catalogue labels can seed job matching. Never publish legacy free text. */
  void initializeFromApplication(WorkerProfile profile, List<String> names) {
    if (!profile.getServiceAreas().isEmpty()) return;
    Set<WorkerServiceArea> selected = new HashSet<>();
    for (String name : names) {
      WorkerServiceArea area = codesByName.get(name);
      if (area != null) selected.add(area);
    }
    replace(profile, selected);
  }

  void replace(WorkerProfile profile, Set<WorkerServiceArea> selected) {
    selected.removeIf(area ->
        !area.wardCode().isEmpty()
            && selected.contains(new WorkerServiceArea(area.provinceCode(), "")));
    profile.replaceServiceAreas(selected);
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
