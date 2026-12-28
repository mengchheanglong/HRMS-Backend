package com.kit.hrms.modules.integration.dto;

import java.time.Instant;

/** Exactly the 7 published fields for GET /api/v1/hrms/directory/units (IR-HRMS-04). */
public record OrgUnitItem(
        String unitId,
        String parentUnitId,
        String unitCode,
        String unitName,
        String unitStatus,
        long revision,
        Instant updatedAt) {
}
