package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface EmployeeLookup {

    EmployeeRef get(UUID employeeId);

    /** Unknown IDs are left out of the result. */
    Map<UUID, EmployeeRef> getAll(Collection<UUID> employeeIds);

    /** Drafts and discarded records are never included. */
    List<EmployeeRef> findRegistered(EmployeeFilter filter);

    /** For the extras: everyone who worked here on at least one day of the period. */
    List<EmployeeRef> findEmployedBetween(LocalDate from, LocalDate to);
}
