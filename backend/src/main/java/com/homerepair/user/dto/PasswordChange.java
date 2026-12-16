package com.homerepair.user.dto;

public record PasswordChange(String currentPassword, String newPassword, String confirmPassword) {

  @Override
  public String toString() {
    return "PasswordChange[redacted]";
  }
}
