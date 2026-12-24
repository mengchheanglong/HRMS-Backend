package com.kit.hrms.modules.organization.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ReportingLines {

    Optional<UUID> currentSupervisor(UUID employeeId);

    Set<UUID> currentDirectReports(UUID supervisorEmployeeId);
}
