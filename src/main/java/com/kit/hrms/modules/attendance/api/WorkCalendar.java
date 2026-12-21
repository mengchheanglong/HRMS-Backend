package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface WorkCalendar {

    /** One entry per calendar day. */
    List<WorkDay> days(UUID employeeId, LocalDate from, LocalDate to);
}
