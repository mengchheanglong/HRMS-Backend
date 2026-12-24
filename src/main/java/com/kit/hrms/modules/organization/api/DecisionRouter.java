package com.kit.hrms.modules.organization.api;

import java.util.UUID;

/** Who decides: docs/security.md, section 6. There is no second implementation anywhere. */
public interface DecisionRouter {

    DecisionRoute route(UUID employeeId, boolean confidential);

    /**
     * Call it before revealing any result, and again in the transaction that saves the decision.
     *
     * @param takeoverReason needed when an HR officer decides instead of the supervisor, otherwise null
     */
    DecisionRoute requireDecisionMaker(UUID employeeId, boolean confidential, String takeoverReason);
}
