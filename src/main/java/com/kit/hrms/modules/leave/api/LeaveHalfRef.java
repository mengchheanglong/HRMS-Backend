package com.kit.hrms.modules.leave.api;

import java.time.LocalDate;
import java.util.UUID;

public record LeaveHalfRef(UUID employeeId, LocalDate date, boolean firstHalf, boolean secondHalf) {
}
