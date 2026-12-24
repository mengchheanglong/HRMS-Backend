package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.UUID;

/** Null leaves a field as it is. {@code register} turns a draft into a registered employee. */
public record PublishedChange(EmployeeStatus status, LocalDate statusEffectiveDate,
        UUID departmentId, UUID positionId, String positionTitle, boolean register) {
}
