package com.kit.hrms.modules.attendance.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ApprovedOvertime(UUID requestId, UUID employeeId, LocalDate date, BigDecimal hours) {
}
