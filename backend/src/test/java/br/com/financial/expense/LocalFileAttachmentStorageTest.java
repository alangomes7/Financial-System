package br.com.financial.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.shared.exceptions.InvalidRequestException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileAttachmentStorageTest {

  @TempDir Path tempDir;

  @Test
  void storesLoadsAndDeletesFilesSafelyAndBlocksPathTraversal() {
    AttachmentProperties properties = new AttachmentProperties();
    properties.setStorageDir(tempDir.toString());
    LocalFileAttachmentStorage storage = new LocalFileAttachmentStorage(properties);

    byte[] data = "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII);
    storage.store("abc-123.pdf", data);

    assertThat(storage.load("abc-123.pdf")).isEqualTo(data);

    storage.delete("abc-123.pdf");

    assertThatThrownBy(() -> storage.store("../escape.pdf", data))
        .isInstanceOf(InvalidRequestException.class);
    assertThatThrownBy(() -> storage.load("nested/file.pdf"))
        .isInstanceOf(InvalidRequestException.class);
  }
}
