package com.kit.hrms.common.storage;

import com.kit.hrms.config.HrmsProperties;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** The only class that talks to the object store. It uses the S3 API, so the server can be replaced. */
@Component
class S3FileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(S3FileStorage.class);

    private final MinioClient client;
    private final FileValidator validator;
    private final String bucket;
    private volatile boolean bucketReady;

    S3FileStorage(MinioClient client, FileValidator validator, HrmsProperties properties) {
        this.client = client;
        this.validator = validator;
        this.bucket = properties.storage().bucket();
    }

    @Override
    public StoredFile store(FileCategory category, MultipartFile file) {
        try {
            return store(category, file.getOriginalFilename(), file.getContentType(), file.getBytes());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public StoredFile store(FileCategory category, String fileName, byte[] content) {
        return store(category, fileName, null, content);
    }

    private StoredFile store(FileCategory category, String fileName, String declaredType, byte[] content) {
        String cleanName = validator.cleanName(fileName);
        String contentType = validator.validate(category, cleanName, declaredType, content);
        String key = UUID.randomUUID().toString();
        call("store", () -> {
            ensureBucket();
            return client.putObject(PutObjectArgs.builder().bucket(bucket).object(key).contentType(contentType)
                    .stream(new ByteArrayInputStream(content), (long) content.length, -1L).build());
        });
        deleteOnRollback(key);
        return new StoredFile(key, cleanName, contentType, content.length, sha256(content));
    }

    @Override
    public InputStream open(String storageKey) {
        return call("open", () -> client.getObject(GetObjectArgs.builder().bucket(bucket).object(storageKey).build()));
    }

    @Override
    public void delete(String storageKey) {
        call("delete", () -> {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(storageKey).build());
            return null;
        });
    }

    private void ensureBucket() throws Exception {
        if (!bucketReady) {
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            bucketReady = true;
        }
    }

    private void deleteOnRollback(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        delete(key);
                    } catch (RuntimeException ex) {
                        log.warn("Could not remove a file after a rollback", ex);
                    }
                }
            }
        });
    }

    private static <T> T call(String action, StorageCall<T> storageCall) {
        try {
            return storageCall.run();
        } catch (Exception ex) {
            throw new IllegalStateException("File storage failed to " + action + " a file", ex);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @FunctionalInterface
    private interface StorageCall<T> {
        T run() throws Exception;
    }
}
