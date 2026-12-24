package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.List;

public record ScheduleDayRef(LocalDate date, ScheduleKind kind, List<TimeInterval> intervals) {
}
