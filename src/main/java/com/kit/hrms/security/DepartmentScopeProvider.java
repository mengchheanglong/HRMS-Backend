package com.kit.hrms.security;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Implemented by the organization module. */
public interface DepartmentScopeProvider {

    Set<UUID> departmentIdsManagedBy(UUID employeeId);

    boolean isInDepartments(UUID employeeId, Set<UUID> departmentIds, LocalDate date);
}
