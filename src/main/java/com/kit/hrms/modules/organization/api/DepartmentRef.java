package com.kit.hrms.modules.organization.api;

import java.util.UUID;

public record DepartmentRef(UUID id, String code, String name, UUID managerEmployeeId, boolean archived) {
}
