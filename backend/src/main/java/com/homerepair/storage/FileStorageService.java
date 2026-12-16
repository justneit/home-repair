package com.homerepair.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Stores private files on the local filesystem under {@code app.storage.root}.
 *
 * <ul>
 *   <li>Storage keys are generated here ({@code <area>/<yyyy>/<MM>/<uuid>.<ext>}); client file
 *       names never reach the filesystem.
 *   <li>Every key is checked against a strict pattern and must resolve inside the root, so a
 *       tampered key cannot escape it (path traversal).
 *   <li>Files written inside a transaction are deleted again if that transaction rolls back, so a
 *       failed operation leaves no orphaned files.
 * </ul>
 */
@Service
public class FileStorageService {

  private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);
  private static final Pattern AREA = Pattern.compile("[a-z][a-z0-9-]{0,40}");
  private static final Pattern KEY =
      Pattern.compile(
          "[a-z][a-z0-9-]{0,40}/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.(jpg|png|webp|pdf|mp4|mov|webm)");

  private final Path root;
  private final Clock clock;

  public FileStorageService(StorageProperties properties, Clock clock) {
    if (properties.root() == null || properties.root().isBlank()) {
      throw new IllegalStateException("app.storage.root (APP_STORAGE_ROOT) must be configured");
    }
    this.root = Path.of(properties.root()).toAbsolutePath().normalize();
    this.clock = clock;
    try {
      Files.createDirectories(root);
    } catch (IOException ex) {
      throw new IllegalStateException("Cannot create storage directory " + root, ex);
    }
  }

  /** Writes the file and returns its storage key. Requires an active transaction. */
  public String store(String area, UploadedFileValidator.ValidatedFile file) {
    if (!AREA.matcher(area).matches()) {
      throw new IllegalArgumentException("Invalid storage area");
    }
    LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
    String key =
        "%s/%04d/%02d/%s.%s"
            .formatted(
                area,
                today.getYear(),
                today.getMonthValue(),
                UUID.randomUUID(),
                file.kind().extension());
    Path target = resolve(key);
    try {
      Files.createDirectories(target.getParent());
      Files.write(target, file.content(), StandardOpenOption.CREATE_NEW);
    } catch (IOException ex) {
      throw new UncheckedIOException("Could not store file", ex);
    }
    deleteOnRollback(key);
    return key;
  }

  public byte[] read(String key) {
    try {
      return Files.readAllBytes(resolve(key));
    } catch (IOException ex) {
      throw new UncheckedIOException("Could not read stored file", ex);
    }
  }

  public void deleteAfterCommit(String key) {
    if (key != null) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              delete(key);
            }
          });
    }
  }

  public void delete(String key) {
    try {
      Files.deleteIfExists(resolve(key));
    } catch (IOException ex) {
      log.warn("Could not delete stored file {}", key, ex);
    }
  }

  /** Retries failed deletions and removes files left by an interrupted upload. */
  public void removeOrphans(String area, Instant olderThan, Predicate<String> referenced) {
    if (!AREA.matcher(area).matches()) throw new IllegalArgumentException("Invalid storage area");
    Path directory = root.resolve(area);
    if (!Files.isDirectory(directory)) return;
    try (var paths =
        Files.find(
            directory,
            3,
            (path, attributes) ->
                attributes.isRegularFile()
                    && attributes.lastModifiedTime().toInstant().isBefore(olderThan))) {
      paths
          .map(path -> root.relativize(path).toString().replace(java.io.File.separatorChar, '/'))
          .filter(key -> KEY.matcher(key).matches())
          .filter(key -> !referenced.test(key))
          .forEach(this::delete);
    } catch (IOException | UncheckedIOException ex) {
      log.warn("Could not scan for orphaned files in {}", area, ex);
    }
  }

  Path resolve(String key) {
    if (key == null || !KEY.matcher(key).matches()) {
      throw new IllegalArgumentException("Invalid storage key");
    }
    Path path = root.resolve(key).normalize();
    if (!path.startsWith(root)) {
      throw new IllegalArgumentException("Invalid storage key");
    }
    return path;
  }

  private void deleteOnRollback(String key) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      throw new IllegalStateException("Files must be stored inside a transaction");
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) {
              delete(key);
            }
          }
        });
  }
}
