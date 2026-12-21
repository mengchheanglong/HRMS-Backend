package com.kit.hrms.modules.organization.api;

import java.util.UUID;

public record PositionRef(UUID id, String title, UUID departmentId, boolean archived) {
}
