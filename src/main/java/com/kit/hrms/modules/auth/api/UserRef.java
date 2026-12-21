package com.kit.hrms.modules.auth.api;

import java.util.UUID;

public record UserRef(UUID id, String username, UUID employeeId, boolean active) {
}
