package com.kit.hrms.modules.leave.api;

import java.util.List;

public interface AvailabilityProjectionSource {

    /** Shared windows only, also past and cancelled ones. */
    List<PublishedAvailability> capture();
}
