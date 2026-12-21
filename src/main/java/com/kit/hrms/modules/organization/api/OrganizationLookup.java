package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface OrganizationLookup {

    DepartmentRef getDepartment(UUID departmentId);

    PositionRef getPosition(UUID positionId);

    AssignmentRef assignmentOn(UUID employeeId, LocalDate date);

    Set<UUID> departmentIdsManagedBy(UUID employeeId);

    List<UUID> employeeIdsInDepartment(UUID departmentId, LocalDate date);
}
