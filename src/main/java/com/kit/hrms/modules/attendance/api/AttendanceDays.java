package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** The one calculator of day status. Lists, the team summary and reports all use it. */
public interface AttendanceDays {

    List<AttendanceDayRef> days(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
