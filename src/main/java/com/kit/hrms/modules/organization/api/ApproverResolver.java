package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface ApproverResolver {

    /** Empty means HR decides. */
    Optional<UUID> resolveApprover(UUID employeeId, LocalDate date);
}
