package com.kit.hrms.modules.organization.api;

import java.util.UUID;

public interface OrganizationLookup {

    DepartmentRef getDepartment(UUID departmentId);

    PositionRef getPosition(UUID positionId);
}
