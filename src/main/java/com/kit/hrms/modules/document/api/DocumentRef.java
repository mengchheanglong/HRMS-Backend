package com.kit.hrms.modules.document.api;

import java.time.Instant;
import java.util.UUID;

public record DocumentRef(UUID id, UUID employeeId, DocumentCategory category, String fileName,
        String contentType, long sizeBytes, Instant uploadedAt) {
}
