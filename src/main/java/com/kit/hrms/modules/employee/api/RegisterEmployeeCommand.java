package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.UUID;

public record RegisterEmployeeCommand(String fullName, String khmerName, String personalEmail,
        String phone, LocalDate hireDate, EmploymentType employmentType,
        UUID departmentId, UUID positionId, UUID approverEmployeeId) {
}
