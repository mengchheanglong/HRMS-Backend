package com.kit.hrms.modules.leave.api;

import java.time.Instant;

/** Exactly the fields that AMS may receive. IDs are external IDs. */
public record PublishedAvailability(String availabilityId, String employeeId, Instant startAt, Instant endAt,
        String availabilityStatus, long revision, Instant updatedAt) {
}
