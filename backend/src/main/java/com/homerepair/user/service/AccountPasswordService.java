package com.homerepair.user.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.dto.PasswordChange;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.user.validation.ValidPassword;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountPasswordService {
  private final UserRepository users;
  private final PasswordEncoder passwords;

  public AccountPasswordService(UserRepository users, PasswordEncoder passwords) {
    this.users = users;
    this.passwords = passwords;
  }

  @Transactional
  public void change(AuthenticatedUser principal, Role role, PasswordChange request) {
    if (request.newPassword() == null
        || request.newPassword().isBlank()
        || !ValidPassword.Validator.isAcceptable(request.newPassword())) {
      throw invalid("newPassword", "Mật khẩu mới cần ít nhất 8 ký tự và tối đa 72 byte.");
    }
    if (!request.newPassword().equals(request.confirmPassword())) {
      throw invalid("confirmPassword", "Mật khẩu xác nhận không khớp.");
    }
    var user =
        users
            .findByIdForUpdate(principal.id())
            .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if (user.getRole() != role || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    if (user.getPasswordHash() == null) {
      throw invalid("currentPassword", "Tài khoản đăng nhập bằng Google chưa có mật khẩu.");
    }
    if (request.currentPassword() == null
        || request.currentPassword().isBlank()
        || request.currentPassword().length() > ValidPassword.MAX_BYTES
        || !ValidPassword.Validator.fitsBcryptLimit(request.currentPassword())
        || !passwords.matches(request.currentPassword(), user.getPasswordHash())) {
      throw invalid("currentPassword", "Mật khẩu hiện tại không đúng.");
    }
    if (request.currentPassword().equals(request.newPassword())) {
      throw invalid("newPassword", "Mật khẩu mới phải khác mật khẩu hiện tại.");
    }
    user.changePassword(passwords.encode(request.newPassword()));
  }

  private static ApiException invalid(String field, String message) {
    return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, message));
  }
}
