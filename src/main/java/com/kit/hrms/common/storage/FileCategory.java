package com.kit.hrms.common.storage;

import java.util.Set;

/** Allowed types and sizes. See docs/api-conventions.md, section 7. */
public enum FileCategory {
    STAFF_DOCUMENT(10, true),
    LEAVE_ATTACHMENT(10, true),
    REQUESTED_DOCUMENT(10, true),
    CONTRACT(10, true),
    CV(5, false),
    APPLICANT_DOCUMENT(5, true),
    CERTIFICATE(5, true);

    private static final Set<String> PDF = Set.of("application/pdf");
    private static final Set<String> PDF_AND_IMAGES = Set.of("application/pdf", "image/jpeg", "image/png");

    private final long maxBytes;
    private final boolean imagesAllowed;

    FileCategory(int maxMegabytes, boolean imagesAllowed) {
        this.maxBytes = maxMegabytes * 1024L * 1024L;
        this.imagesAllowed = imagesAllowed;
    }

    public long maxBytes() {
        return maxBytes;
    }

    public Set<String> contentTypes() {
        return imagesAllowed ? PDF_AND_IMAGES : PDF;
    }
}
