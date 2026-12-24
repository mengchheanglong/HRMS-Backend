package com.kit.hrms.common.workflow;

import java.util.List;
import java.util.UUID;

/** Items that wait for a decision. Implemented by leave and attendance; {@code /decisions} asks every source. */
public interface DecisionSource {

    /**
     * @param supervisorEmployeeId null when the caller supervises nobody
     * @param hr true to add the items that wait for HR
     * @param confidentialAllowed false leaves confidential items out, without a hint that they exist
     */
    List<PendingDecisionRef> pendingFor(UUID supervisorEmployeeId, boolean hr, boolean confidentialAllowed);
}
