package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by appointments in the employment module
 */
@Deprecated
public interface AssignmentCommands {

    /** Closes the current one, opens the next. */
    UUID changeAssignment(ChangeAssignmentCommand command);

    /** Called when an employee departs. */
    void endAssignment(UUID employeeId, LocalDate lastDay);
}
