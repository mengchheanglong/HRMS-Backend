package com.kit.hrms.modules.employee.api;

import java.util.List;

public interface EmployeeProjectionSource {

    /** Registered employees only, also inactive and separated ones. */
    List<PublishedEmployee> capture();
}
