package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by {@link WorkSchedules}
 */
@Deprecated
public interface WorkCalendar {

    /** One entry per calendar day. */
    List<WorkDay> days(UUID employeeId, LocalDate from, LocalDate to);
}
