package com.homerepair.customer.dto;

import com.homerepair.user.validation.VietnamesePhoneNumber;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileUpdate(
    @NotBlank @Size(max = 100) String fullName,
    @NotBlank @Size(max = 40) @VietnamesePhoneNumber String phoneNumber) {}
