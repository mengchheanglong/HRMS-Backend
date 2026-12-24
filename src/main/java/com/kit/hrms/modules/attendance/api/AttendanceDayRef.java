package com.kit.hrms.modules.attendance.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

public record AttendanceDayRef(UUID employeeId, LocalDate date, DayStatus status, Set<DayFlag> flags,
        Instant effectiveIn, Instant effectiveOut, Integer workMinutes) {
}
