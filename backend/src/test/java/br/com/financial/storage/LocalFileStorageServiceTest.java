package br.com.financial.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.storage.FileStorageService.StoredObjectInfo;
import br.com.financial.support.TestFileFixtures;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageServiceTest {

  @TempDir Path tempDir;

  @Test
  void shouldStoreLoadPersistAcrossRestartsAndDeleteFiles() throws Exception {
    StorageProperties props = new StorageProperties();
    props.setLocalBaseDir(tempDir.toString());
    LocalFileStorageService storage = new LocalFileStorageService(props);

    UUID companyId = UUID.randomUUID();
    byte[] payload = TestFileFixtures.pngBytes(128);
    StoredFile stored =
        storage.store(companyId, StorageCategory.CUSTOMER_PHOTOS, "avatar.png", "image/png", payload);

    assertThat(stored.storageKey()).startsWith(companyId + "/customers/photos/");
    assertThat(stored.storageKey()).endsWith(".png");
    assertThat(storage.exists(stored.storageKey())).isTrue();

    // Simulate application restart with a fresh service instance pointing to the same directory
    LocalFileStorageService restartedStorage = new LocalFileStorageService(props);
    assertThat(restartedStorage.exists(stored.storageKey())).isTrue();
    assertThat(restartedStorage.loadAsBytes(stored.storageKey())).isEqualTo(payload);
    assertThat(restartedStorage.loadAsResource(stored.storageKey()).contentLength())
        .isEqualTo(payload.length);

    assertThat(restartedStorage.delete(stored.storageKey())).isTrue();
    assertThat(restartedStorage.exists(stored.storageKey())).isFalse();
    assertThatThrownBy(() -> restartedStorage.loadAsResource(stored.storageKey()))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void shouldRejectPathTraversalAndListOldObjectsExcludingTempFiles() throws Exception {
    StorageProperties props = new StorageProperties();
    props.setLocalBaseDir(tempDir.toString());
    LocalFileStorageService storage = new LocalFileStorageService(props);

    assertThatThrownBy(() -> storage.loadAsResource("../outside.txt"))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> storage.loadAsResource("/etc/passwd"))
        .isInstanceOf(BadRequestException.class);
    assertThatThrownBy(() -> storage.loadAsResource("company/../../secret.pdf"))
        .isInstanceOf(BadRequestException.class);

    UUID companyId = UUID.randomUUID();
    StoredFile oldFile =
        storage.store(
            companyId,
            StorageCategory.REMINDER_ATTACHMENTS,
            "old.pdf",
            "application/pdf",
            TestFileFixtures.pdfBytes(100));
    StoredFile freshFile =
        storage.store(
            companyId,
            StorageCategory.REMINDER_ATTACHMENTS,
            "fresh.pdf",
            "application/pdf",
            TestFileFixtures.pdfBytes(100));

    Path oldPath = storage.resolveSafePath(oldFile.storageKey());
    Files.setLastModifiedTime(
        oldPath, FileTime.from(Instant.now().minus(48, ChronoUnit.HOURS)));
    Path tmpSibling = oldPath.resolveSibling("ignored.tmp");
    Files.writeString(tmpSibling, "tmp");
    Files.setLastModifiedTime(
        tmpSibling, FileTime.from(Instant.now().minus(48, ChronoUnit.HOURS)));

    List<StoredObjectInfo> older =
        storage.listObjectsOlderThan(Instant.now().minus(12, ChronoUnit.HOURS));
    assertThat(older)
        .extracting(StoredObjectInfo::storageKey)
        .containsExactly(oldFile.storageKey())
        .doesNotContain(freshFile.storageKey());
  }
}
