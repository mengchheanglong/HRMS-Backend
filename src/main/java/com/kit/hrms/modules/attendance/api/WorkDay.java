package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.time.LocalTime;

public record WorkDay(LocalDate date, DayKind kind, LocalTime start, LocalTime end) {
}
