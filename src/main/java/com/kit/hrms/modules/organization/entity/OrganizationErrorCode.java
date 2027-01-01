package com.kit.hrms.modules.organization.entity;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum OrganizationErrorCode implements ErrorCode {
    UNIT_IN_USE(HttpStatus.CONFLICT, "The organizational unit is in use and cannot be deactivated."),
    POSITION_IN_USE(HttpStatus.CONFLICT, "The position is in use and cannot be deactivated."),
    HIERARCHY_CYCLE(HttpStatus.UNPROCESSABLE_CONTENT, "This parent change would create a cycle in the unit hierarchy."),
    REPORTING_CYCLE(HttpStatus.UNPROCESSABLE_CONTENT, "This reporting line would create a supervision cycle."),
    SUPERVISOR_NOT_ELIGIBLE(HttpStatus.UNPROCESSABLE_CONTENT, "The supervisor must be a registered active employee."),
    NOT_DECISION_MAKER(HttpStatus.FORBIDDEN, "You are not the current decision maker for this request.");

    private final HttpStatus status;
    private final String defaultMessage;

    OrganizationErrorCode(HttpStatus status, String defaultMessage) {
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
