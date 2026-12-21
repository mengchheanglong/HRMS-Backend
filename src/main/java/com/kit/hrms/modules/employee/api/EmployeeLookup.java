package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface EmployeeLookup {

    EmployeeRef get(UUID employeeId);

    Map<UUID, EmployeeRef> getAll(Collection<UUID> employeeIds);

    List<EmployeeRef> findEmployedBetween(LocalDate from, LocalDate to);
}
