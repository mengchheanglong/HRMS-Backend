package com.kit.hrms.modules.leave.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum LeaveErrorCode implements ErrorCode {
    LEAVE_OVERLAP(HttpStatus.CONFLICT, "This leave request overlaps an existing pending or approved leave."),
    INSUFFICIENT_BALANCE(HttpStatus.CONFLICT, "Insufficient leave balance."),
    LEAVE_QUANTITY_CHANGED(HttpStatus.CONFLICT, "The calculated leave quantity has changed since the request was viewed."),
    NOT_DECISION_MAKER(HttpStatus.CONFLICT, "You are not the decision maker for this request."),
    EMPLOYEE_NOT_ACTIVE(HttpStatus.CONFLICT, "Leave cannot be approved for an employee who is not active."),
    LEAVE_ALREADY_STARTED(HttpStatus.CONFLICT, "Leave has already started and can only be cancelled by HR."),
    CANCELLATION_PENDING(HttpStatus.CONFLICT, "A cancellation request is already pending for this leave."),
    OPENING_EXISTS(HttpStatus.CONFLICT, "An opening balance already exists for this employee, leave type, and year."),
    LEAVE_TYPE_IN_USE(HttpStatus.CONFLICT, "This leave type has existing requests and cannot change tracking or confidentiality."),
    NO_WORKING_DAYS(HttpStatus.UNPROCESSABLE_CONTENT, "The selected dates contain no scheduled working days."),
    NO_WORK_SCHEDULE(HttpStatus.UNPROCESSABLE_CONTENT, "The employee has no work schedule for one or more selected dates."),
    NO_OPENING_BALANCE(HttpStatus.UNPROCESSABLE_CONTENT, "No opening balance has been recorded for this leave type and year."),
    LEAVE_CROSSES_YEAR(HttpStatus.UNPROCESSABLE_CONTENT, "A leave request must stay within a single calendar year."),
    LEAVE_TOO_LATE(HttpStatus.UNPROCESSABLE_CONTENT, "The start date is further in the past than policy allows."),
    HALF_DAY_NOT_POSSIBLE(HttpStatus.UNPROCESSABLE_CONTENT, "Half-day leave requires a single workday with two scheduled intervals.");

    private final HttpStatus status;
    private final String defaultMessage;

    LeaveErrorCode(HttpStatus status, String defaultMessage) {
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
