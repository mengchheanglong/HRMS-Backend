package com.kit.hrms.modules.attendance.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum AttendanceErrorCode implements ErrorCode {
    NOT_CHECKED_IN(HttpStatus.CONFLICT, "You have not checked in today."),
    CORRECTION_PENDING(HttpStatus.CONFLICT, "A correction request is already pending for this date."),
    PATTERN_IN_USE(HttpStatus.CONFLICT, "This work pattern has already been assigned and cannot be edited."),
    SCHEDULE_CONFLICT(HttpStatus.CONFLICT, "This schedule assignment conflicts with an existing assignment."),
    NOT_DECISION_MAKER(HttpStatus.CONFLICT, "You are not the decision maker for this request."),
    CORRECTION_WINDOW_CLOSED(HttpStatus.UNPROCESSABLE_CONTENT, "This date is outside the allowed correction window."),
    INTERVALS_INVALID(HttpStatus.UNPROCESSABLE_CONTENT, "Schedule intervals must be ordered, non-overlapping, and within one day."),
    DATE_RANGE_TOO_LONG(HttpStatus.UNPROCESSABLE_CONTENT, "Date range cannot exceed 92 days."),
    OVERTIME_OVERLAP(HttpStatus.CONFLICT, "Overtime overlaps an existing pending or approved overtime request."),
    OVERTIME_DURING_SCHEDULE(HttpStatus.UNPROCESSABLE_CONTENT, "Overtime must be outside scheduled work hours."),
    OVERTIME_DATE_OUT_OF_RANGE(HttpStatus.UNPROCESSABLE_CONTENT, "Overtime can only be requested from 7 days back to 30 days ahead.");

    private final HttpStatus status;
    private final String defaultMessage;

    AttendanceErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String defaultMessage() {
        return defaultMessage;
    }
}
