package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.UUID;

public record EmployeeRef(UUID id, String staffNo, String fullName, String workEmail,
        EmployeeStatus status, EmploymentType employmentType,
        LocalDate hireDate, LocalDate departureDate) {
}
