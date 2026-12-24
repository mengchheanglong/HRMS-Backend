package com.kit.hrms.modules.organization.api;

import java.util.UUID;

public record DepartmentRef(UUID id, String externalId, String code, String name, UUID parentId, boolean active) {
}
