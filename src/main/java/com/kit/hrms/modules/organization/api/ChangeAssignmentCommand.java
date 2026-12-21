package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.UUID;

public record ChangeAssignmentCommand(UUID employeeId, UUID departmentId, UUID positionId,
        UUID approverEmployeeId, LocalDate effectiveFrom, String reason, UUID promotionRequestId) {
}
