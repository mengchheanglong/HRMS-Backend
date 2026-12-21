package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.UUID;

public interface EmployeeDepartures {

    void recordDeparture(UUID employeeId, LocalDate departureDate, EmployeeStatus status, String reason);
}
