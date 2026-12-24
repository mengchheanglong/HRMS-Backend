package com.kit.hrms.modules.employee.api;

import java.time.Instant;
import java.time.LocalDate;

/** Exactly the fields that other products may receive. IDs are external IDs. */
public record PublishedEmployee(String employeeId, String displayName, String workEmail, String unitId,
        String positionTitle, EmployeeStatus employmentStatus, LocalDate statusEffectiveDate, long revision,
        Instant updatedAt) {
}
