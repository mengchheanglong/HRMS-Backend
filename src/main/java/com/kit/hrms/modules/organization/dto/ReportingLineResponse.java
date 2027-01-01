package com.kit.hrms.modules.organization.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import java.time.LocalDate;
import java.util.UUID;

public record ReportingLineResponse(
        UUID id,
        EmployeeSummary employee,
        EmployeeSummary supervisor,
        boolean supervisorEligible,
        LocalDate startedOn,
        LocalDate endedOn,
        String reason,
        Integer movedItems) {
}
