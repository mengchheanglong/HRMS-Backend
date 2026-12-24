package com.kit.hrms.modules.attendance.api;

/** In the order in which the conditions are checked. See docs/features/attendance.md. */
public enum DayStatus {
    OPEN,
    COMPLETE,
    MISSING_CHECK_OUT,
    ON_LEAVE,
    NON_WORKING,
    NO_RECORD,
    AWAITING_CHECK_IN,
    SCHEDULED
}
