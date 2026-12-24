package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by a status change to SEPARATED in the employment module
 */
@Deprecated
public interface EmployeeDepartures {

    void recordDeparture(UUID employeeId, LocalDate departureDate, EmployeeStatus status, String reason);
}
