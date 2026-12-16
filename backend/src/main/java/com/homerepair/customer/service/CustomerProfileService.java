package com.homerepair.customer.service;

import com.homerepair.auth.dto.UserResponse;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.customer.dto.ProfileUpdate;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.storage.FileKind;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.PhotoSanitizer;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import com.homerepair.user.service.UserService;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CustomerProfileService {
  private static final Set<FileKind> PHOTO_FORMATS = Set.of(FileKind.JPEG, FileKind.PNG);
  private static final int MAX_PHOTO_SIDE = 512;

  private final CustomerAccountAccess accounts;
  private final UserService users;
  private final FileStorageService storage;
  private final UploadedFileValidator uploads;

  public CustomerProfileService(
      CustomerAccountAccess accounts,
      UserService users,
      FileStorageService storage,
      UploadedFileValidator uploads) {
    this.accounts = accounts;
    this.users = users;
    this.storage = storage;
    this.uploads = uploads;
  }

  @Transactional(readOnly = true)
  public UserResponse get(AuthenticatedUser principal) {
    return UserResponse.from(accounts.read(principal), null);
  }

  @Transactional
  public UserResponse update(AuthenticatedUser principal, ProfileUpdate request) {
    var user = accounts.lock(principal);
    users.updateContact(user, request.fullName(), request.phoneNumber());
    return UserResponse.from(user, null);
  }

  @Transactional
  public UserResponse uploadPhoto(AuthenticatedUser principal, MultipartFile file) {
    var photo = preparePhoto(file);
    var user = accounts.lock(principal);
    var previous = user.getAvatarStorageKey();
    user.changeAvatar(storage.store("customer-avatars", photo));
    storage.deleteAfterCommit(previous);
    return UserResponse.from(user, null);
  }

  @Transactional
  public UserResponse removePhoto(AuthenticatedUser principal) {
    var user = accounts.lock(principal);
    var previous = user.getAvatarStorageKey();
    user.changeAvatar(null);
    storage.deleteAfterCommit(previous);
    return UserResponse.from(user, null);
  }

  @Transactional
  public byte[] readPhoto(AuthenticatedUser principal) {
    String key = accounts.lock(principal).getAvatarStorageKey();
    if (key == null) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
    try {
      return storage.read(key);
    } catch (UncheckedIOException ex) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
  }

  private ValidatedFile preparePhoto(MultipartFile file) {
    var errors = new HashMap<String, String>();
    var upload = uploads.validate(file, PHOTO_FORMATS, "photo", errors);
    if (upload == null) {
      throw invalid("photo", "Chọn ảnh JPG hoặc PNG hợp lệ, có kích thước cho phép.");
    }
    return PhotoSanitizer.png(upload.content(), upload.kind(), MAX_PHOTO_SIDE, "photo");
  }

  private static ApiException invalid(String field, String message) {
    return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, message));
  }
}
