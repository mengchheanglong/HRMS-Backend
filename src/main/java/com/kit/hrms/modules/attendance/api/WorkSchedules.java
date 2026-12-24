package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface WorkSchedules {

    /** One entry per date. */
    List<ScheduleDayRef> resolve(UUID employeeId, LocalDate from, LocalDate to);
}
