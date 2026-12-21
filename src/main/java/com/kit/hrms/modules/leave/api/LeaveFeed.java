package com.kit.hrms.modules.leave.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LeaveFeed {

    List<LeaveDay> approvedDays(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
