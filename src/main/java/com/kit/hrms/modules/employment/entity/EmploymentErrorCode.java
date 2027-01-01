package com.kit.hrms.modules.employment.entity;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum EmploymentErrorCode implements ErrorCode {
    APPOINTMENT_NOT_DUE(HttpStatus.CONFLICT, "An appointment can only be applied on or after its start date."),
    EFFECTIVE_DATE_INVALID(HttpStatus.UNPROCESSABLE_CONTENT,
            "Effective date cannot be in the future or before the previous status effective date."),
    APPOINTMENT_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT,
            "A planned appointment is required to return a separated employee to ACTIVE.");

    private final HttpStatus status;
    private final String defaultMessage;

    EmploymentErrorCode(HttpStatus status, String defaultMessage) {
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
