package com.kit.hrms.modules.leave.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LeaveDay(UUID leaveRequestDayId, UUID employeeId, LocalDate date,
        BigDecimal fraction, boolean paid) {
}
