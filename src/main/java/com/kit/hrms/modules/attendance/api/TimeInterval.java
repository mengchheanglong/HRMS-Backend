package com.kit.hrms.modules.attendance.api;

import java.time.LocalTime;

public record TimeInterval(LocalTime start, LocalTime end) {
}
