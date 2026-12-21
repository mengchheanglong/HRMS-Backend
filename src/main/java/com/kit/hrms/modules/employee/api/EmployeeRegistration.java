package com.kit.hrms.modules.employee.api;

import java.util.UUID;

public interface EmployeeRegistration {

    /** Creates the employee and first assignment. */
    UUID register(RegisterEmployeeCommand command);
}
