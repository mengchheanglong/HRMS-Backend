package com.kit.hrms.security;

import java.util.Set;
import java.util.UUID;

/**
 * The signed-in user, loaded from the database on every request.
 *
 * @param employmentActive false when the linked employee is not {@code ACTIVE}; true for an account without one
 */
public record AuthenticatedUser(UUID userId, UUID sessionId, UUID employeeId, String username,
        boolean mustChangePassword, boolean employmentActive, Set<String> permissions) {
}
