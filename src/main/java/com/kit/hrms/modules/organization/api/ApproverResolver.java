package com.kit.hrms.modules.organization.api;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * From the first scope, for extras that are not built yet. See docs/module-interfaces.md, section 4.
 *
 * @deprecated replaced by {@link DecisionRouter}
 */
@Deprecated
public interface ApproverResolver {

    /** Empty means HR decides. */
    Optional<UUID> resolveApprover(UUID employeeId, LocalDate date);
}
