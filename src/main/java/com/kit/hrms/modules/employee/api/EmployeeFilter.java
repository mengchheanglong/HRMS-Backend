package com.kit.hrms.modules.employee.api;

import java.util.UUID;

/** Null means any value. */
public record EmployeeFilter(UUID departmentId, EmployeeStatus status) {
}
