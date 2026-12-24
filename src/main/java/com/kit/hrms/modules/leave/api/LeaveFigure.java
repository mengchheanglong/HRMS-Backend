package com.kit.hrms.modules.leave.api;

import java.math.BigDecimal;
import java.util.UUID;

/** @param used debits minus reversals */
public record LeaveFigure(UUID employeeId, UUID departmentId, String leaveTypeName, BigDecimal used, int cancelledRequests) {
}
