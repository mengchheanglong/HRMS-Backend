package com.kit.hrms.common.storage;

import java.util.Set;

/** Allowed types. Every file may have up to 5 MB. See docs/api-conventions.md, section 7. */
public enum FileCategory {
    STAFF_DOCUMENT("application/pdf", "image/jpeg", "image/png", "text/plain"),
    REQUESTED_DOCUMENT("application/pdf", "image/jpeg", "image/png", "text/plain"),
    CONTRACT("application/pdf", "image/jpeg", "image/png", "text/plain"),
    LEAVE_ATTACHMENT("application/pdf", "image/jpeg", "image/png"),
    CV("application/pdf"),
    APPLICANT_DOCUMENT("application/pdf", "image/jpeg", "image/png"),
    CERTIFICATE("application/pdf", "image/jpeg", "image/png");

    public static final long MAX_BYTES = 5 * 1024 * 1024L;

    private final Set<String> contentTypes;

    FileCategory(String... contentTypes) {
        this.contentTypes = Set.of(contentTypes);
    }

    public Set<String> contentTypes() {
        return contentTypes;
    }
}
