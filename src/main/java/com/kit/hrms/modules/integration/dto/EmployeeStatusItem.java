package com.kit.hrms.modules.integration.dto;

import com.kit.hrms.modules.employee.api.EmployeeStatus;
import java.time.Instant;
import java.time.LocalDate;

/** Exactly the 5 published fields for GET /api/v1/hrms/employee-statuses (IR-HRMS-06, IR-HRMS-07). */
public record EmployeeStatusItem(
        String employeeId,
        EmployeeStatus employmentStatus,
        LocalDate statusEffectiveDate,
        long revision,
        Instant updatedAt) {
}
