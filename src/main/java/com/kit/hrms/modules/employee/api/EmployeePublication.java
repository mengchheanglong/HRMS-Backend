package com.kit.hrms.modules.employee.api;

import java.util.UUID;

/** The only way to change a published field from outside the module. Used by employment and organization. */
public interface EmployeePublication {

    /** Raises the revision at most once per transaction, and returns it. */
    long publish(UUID employeeId, PublishedChange change);

    void positionTitleChanged(UUID positionId, String title);
}
