package com.kit.hrms.modules.auth.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface UserAccounts {

    Optional<UserRef> findByEmployeeId(UUID employeeId);

    Set<UUID> findActiveUserIdsWithPermission(String permission);

    /** No effect if already inactive. */
    void deactivateByEmployeeId(UUID employeeId, String reason);
}
