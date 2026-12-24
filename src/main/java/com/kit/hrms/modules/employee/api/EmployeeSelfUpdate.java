package com.kit.hrms.modules.employee.api;

import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by a profile correction request
 */
@Deprecated
public interface EmployeeSelfUpdate {

    EmployeeContact getContact(UUID employeeId);

    EmployeeContact updateContact(UUID employeeId, UpdateContactCommand command);
}
