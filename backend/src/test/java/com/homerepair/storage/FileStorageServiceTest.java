package com.homerepair.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;

class FileStorageServiceTest {

  @TempDir Path root;
  private FileStorageService storage;
  private final ValidatedFile file =
      new ValidatedFile(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, FileKind.JPEG, "a.jpg");

  @BeforeEach
  void setUp() {
    storage =
        new FileStorageService(
            new StorageProperties(root.toString(), DataSize.ofMegabytes(5)), Clock.systemUTC());
    TransactionSynchronizationManager.initSynchronization();
  }

  @AfterEach
  void tearDown() {
    TransactionSynchronizationManager.clearSynchronization();
  }

  @Test
  void storesUnderGeneratedKeyInsideRoot() {
    String key = storage.store("worker-documents", file);

    assertThat(key).matches("worker-documents/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.jpg");
    assertThat(storage.resolve(key)).startsWith(root).exists();
    assertThat(storage.read(key)).isEqualTo(file.content());
  }

  @Test
  void deletesFilesWhenTheTransactionRollsBack() {
    String key = storage.store("worker-documents", file);
    Path path = storage.resolve(key);

    complete(TransactionSynchronization.STATUS_ROLLED_BACK);

    assertThat(Files.exists(path)).isFalse();
  }

  @Test
  void keepsFilesWhenTheTransactionCommits() {
    String key = storage.store("worker-documents", file);

    complete(TransactionSynchronization.STATUS_COMMITTED);

    assertThat(storage.resolve(key)).exists();
  }

  @Test
  void refusesToStoreOutsideATransaction() {
    TransactionSynchronizationManager.clearSynchronization();
    try {
      assertThatThrownBy(() -> storage.store("worker-documents", file))
          .isInstanceOf(IllegalStateException.class);
    } finally {
      TransactionSynchronizationManager.initSynchronization();
    }
  }

  @Test
  void rejectsTraversalAndMalformedKeys() {
    for (String key :
        new String[] {
          "../secret.txt",
          "worker-documents/../../etc/passwd",
          "/etc/passwd",
          "worker-documents/2026/12/not-a-uuid.jpg",
          "worker-documents/2026/12/00000000-0000-0000-0000-000000000000.exe",
          null
        }) {
      assertThatThrownBy(() -> storage.read(key)).isInstanceOf(IllegalArgumentException.class);
    }
    assertThatThrownBy(() -> storage.store("../escape", file))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static void complete(int status) {
    for (TransactionSynchronization sync :
        TransactionSynchronizationManager.getSynchronizations()) {
      sync.afterCompletion(status);
    }
  }
}
