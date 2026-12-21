package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.UUID;

public interface AssignmentCommands {

    /** Closes the current one, opens the next. */
    UUID changeAssignment(ChangeAssignmentCommand command);

    /** Called when an employee departs. */
    void endAssignment(UUID employeeId, LocalDate lastDay);
}
