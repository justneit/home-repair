package com.homerepair.worker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record WorkerServiceArea(
    @Column(name = "province_code", nullable = false, length = 2) String provinceCode,
    @Column(name = "ward_code", nullable = false, length = 5) String wardCode) {}
