package com.kit.hrms.modules.integration.dto;

import com.kit.hrms.modules.employee.api.EmployeeStatus;
import java.time.Instant;
import java.time.LocalDate;

/** Exactly the 9 published fields for GET /api/v1/hrms/directory/employees (IR-HRMS-05, IR-HRMS-07). */
public record EmployeeDirectoryItem(
        String employeeId,
        String displayName,
        String workEmail,
        String unitId,
        String positionTitle,
        EmployeeStatus employmentStatus,
        LocalDate statusEffectiveDate,
        long revision,
        Instant updatedAt) {
}
