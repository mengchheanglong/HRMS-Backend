package com.kit.hrms.modules.integration.dto;

import java.time.Instant;

/** Exactly the 7 published fields for GET /api/v1/hrms/availability (IR-HRMS-08). */
public record AvailabilityItem(
        String availabilityId,
        String employeeId,
        Instant startAt,
        Instant endAt,
        String availabilityStatus,
        long revision,
        Instant updatedAt) {
}
