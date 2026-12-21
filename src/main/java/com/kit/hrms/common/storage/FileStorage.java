package com.kit.hrms.common.storage;

import java.io.InputStream;
import org.springframework.web.multipart.MultipartFile;

/** Private file storage. The calling module checks access before it opens a file. */
public interface FileStorage {

    /** Validates and stores the file under a random key. It is removed again if the transaction rolls back. */
    StoredFile store(FileCategory category, MultipartFile file);

    StoredFile store(FileCategory category, String fileName, byte[] content);

    InputStream open(String storageKey);

    void delete(String storageKey);
}
