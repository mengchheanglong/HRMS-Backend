package com.kit.hrms.modules.leave.api;

import java.util.UUID;

public interface AvailabilitySharing {

    /** Shares the windows that have not ended, after the scheduling flag was turned on. */
    void shareOpenWindows(UUID employeeId);
}
