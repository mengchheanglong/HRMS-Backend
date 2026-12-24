package com.kit.hrms.modules.auth.api;

import java.util.UUID;

public record UserRef(UUID id, String externalId, String username, UUID employeeId, boolean active) {
}
