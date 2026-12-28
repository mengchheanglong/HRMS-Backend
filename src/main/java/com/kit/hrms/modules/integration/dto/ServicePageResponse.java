package com.kit.hrms.modules.integration.dto;

import java.time.Instant;
import java.util.List;

/** Envelope-free paged response for /api/v1/hrms/* operations (IR-HRMS-01, IR-HRMS-03). */
public record ServicePageResponse<T>(
        String snapshotId,
        Instant snapshotAt,
        List<T> items,
        String nextCursor) {
}
