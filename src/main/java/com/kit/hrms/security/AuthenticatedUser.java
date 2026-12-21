package com.kit.hrms.security;

import java.util.Set;
import java.util.UUID;

/** The signed-in user, loaded from the database on every request. */
public record AuthenticatedUser(UUID userId, UUID sessionId, UUID employeeId, String username,
        boolean mustChangePassword, Set<String> permissions) {
}
