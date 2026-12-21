package com.kit.hrms.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kit.hrms.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class FileStorageIT extends IntegrationTest {

    private static final byte[] PDF = "%PDF-1.7 fictional".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private FileStorage storage;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    @DisplayName("NFR-08 a stored file can be read back, and its key says nothing about it")
    void storeAndOpen() throws Exception {
        StoredFile file = storage.store(FileCategory.CV, "../secret/My CV.pdf", PDF);
        assertThat(file.fileName()).isEqualTo("My CV.pdf");
        assertThat(file.contentType()).isEqualTo("application/pdf");
        assertThat(file.storageKey()).doesNotContain("CV");
        try (var content = storage.open(file.storageKey())) {
            assertThat(content.readAllBytes()).isEqualTo(PDF);
        }
    }

    @Test
    @DisplayName("NFR-04 a rolled-back transaction leaves no file behind")
    void rollback() {
        AtomicReference<StoredFile> stored = new AtomicReference<>();
        transaction.executeWithoutResult(status -> {
            stored.set(storage.store(FileCategory.CV, "cv.pdf", PDF));
            status.setRollbackOnly();
        });
        assertThatThrownBy(() -> storage.open(stored.get().storageKey())).isInstanceOf(IllegalStateException.class);
    }
}
