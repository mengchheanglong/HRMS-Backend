package com.kit.hrms.modules.employee.api;

import java.util.UUID;

public interface EmployeeSelfUpdate {

    EmployeeContact getContact(UUID employeeId);

    EmployeeContact updateContact(UUID employeeId, UpdateContactCommand command);
}
