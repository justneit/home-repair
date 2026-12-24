package com.homerepair.worker.controller;

import com.homerepair.worker.dto.WorkerProfiles.ServiceArea;
import com.homerepair.worker.service.WorkerServiceAreas;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ServiceAreaController {
  private final WorkerServiceAreas areas;

  public ServiceAreaController(WorkerServiceAreas areas) {
    this.areas = areas;
  }

  @GetMapping("/api/v1/service-areas")
  public List<ServiceArea> list() {
    return areas.catalogue();
  }
}
