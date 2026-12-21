package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

public interface AttendanceRefresh {

    /** Leave was approved or cancelled. */
    void recompute(UUID employeeId, Collection<LocalDate> dates);
}
