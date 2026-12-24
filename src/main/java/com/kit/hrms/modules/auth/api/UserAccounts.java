package com.kit.hrms.modules.auth.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserAccounts {

    Optional<UserRef> findByEmployeeId(UUID employeeId);

    /** False for a deactivated account and for an employee without one. */
    boolean hasRole(UUID employeeId, String roleCode);

    Set<UUID> findActiveUserIdsWithPermission(String permission);

    /** No effect if already inactive. The reason is a safe code, not free text. */
    void deactivateByEmployeeId(UUID employeeId, String reasonCategory);
}
