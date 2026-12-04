package br.com.financial.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.shared.exceptions.InvalidRequestException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileAttachmentStorageTest {

  @TempDir Path tempDir;

  @Test
  void partitionsFilesByCompanyAndBlocksPathTraversal() {
    AttachmentProperties properties = new AttachmentProperties();
    properties.setStorageDir(tempDir.toString());
    LocalFileAttachmentStorage storage = new LocalFileAttachmentStorage(properties);

    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    byte[] data = "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII);

    storage.store(companyA, "abc-123.pdf", data);

    assertThat(Files.exists(tempDir.resolve(companyA.toString()).resolve("abc-123.pdf"))).isTrue();
    assertThat(storage.load(companyA, "abc-123.pdf")).isEqualTo(data);
    assertThatThrownBy(() -> storage.load(companyB, "abc-123.pdf")).isInstanceOf(Exception.class);

    storage.delete(companyA, "abc-123.pdf");
    assertThat(Files.exists(tempDir.resolve(companyA.toString()).resolve("abc-123.pdf"))).isFalse();

    assertThatThrownBy(() -> storage.store(companyA, "../escape.pdf", data))
        .isInstanceOf(InvalidRequestException.class);
    assertThatThrownBy(() -> storage.load(companyA, "nested/file.pdf"))
        .isInstanceOf(InvalidRequestException.class);
    assertThatThrownBy(() -> storage.store(null, "abc.pdf", data))
        .isInstanceOf(InvalidRequestException.class);
  }
}
