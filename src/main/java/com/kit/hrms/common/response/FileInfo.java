package com.kit.hrms.common.response;

import java.time.Instant;
import java.util.UUID;

/** Describes a stored file. Never add the storage key here. */
public record FileInfo(UUID id, String fileName, String contentType, long sizeBytes, Instant uploadedAt) {
}
