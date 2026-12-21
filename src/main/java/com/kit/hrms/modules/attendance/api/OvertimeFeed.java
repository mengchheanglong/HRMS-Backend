package com.kit.hrms.modules.attendance.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OvertimeFeed {

    List<ApprovedOvertime> approvedBetween(Collection<UUID> employeeIds, LocalDate from, LocalDate to);
}
