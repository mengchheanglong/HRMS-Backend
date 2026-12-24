package com.kit.hrms.modules.leave.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** @param leaveTypeName null when the type is confidential */
public record LeavePeriodRef(UUID employeeId, LocalDate startDate, LocalDate endDate,
        BigDecimal quantity, String leaveTypeName) {
}
