package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by nothing: day statuses are calculated when read
 */
@Deprecated
public interface AttendanceRefresh {

    /** Leave was approved or cancelled. */
    void recompute(UUID employeeId, Collection<LocalDate> dates);
}
