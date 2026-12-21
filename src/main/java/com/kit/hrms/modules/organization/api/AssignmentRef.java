package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.UUID;

public record AssignmentRef(UUID id, UUID employeeId, UUID departmentId, UUID positionId,
        UUID approverEmployeeId, LocalDate effectiveFrom, LocalDate effectiveTo) {
}
