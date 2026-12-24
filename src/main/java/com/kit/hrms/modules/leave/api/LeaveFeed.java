package com.kit.hrms.modules.leave.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by {@link ApprovedLeave}
 */
@Deprecated
public interface LeaveFeed {

    List<LeaveDay> approvedDays(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
