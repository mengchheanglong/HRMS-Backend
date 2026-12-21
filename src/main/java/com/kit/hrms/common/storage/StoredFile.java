package com.kit.hrms.common.storage;

/** What a module saves about a file. The storage key must never leave the backend. */
public record StoredFile(String storageKey, String fileName, String contentType, long sizeBytes, String sha256) {
}
