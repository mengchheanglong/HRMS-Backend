package com.kit.hrms.modules.employee.api;

import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by a draft and its first appointment
 */
@Deprecated
public interface EmployeeRegistration {

    /** Creates the employee and first assignment. */
    UUID register(RegisterEmployeeCommand command);
}
