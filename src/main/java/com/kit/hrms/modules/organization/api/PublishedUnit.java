package com.kit.hrms.modules.organization.api;

import java.time.Instant;

/** Exactly the fields that other products may receive. IDs are external IDs. */
public record PublishedUnit(String unitId, String parentUnitId, String unitCode, String unitName, String unitStatus,
        long revision, Instant updatedAt) {
}
