package com.kit.hrms.modules.employee.entity;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum EmployeeErrorCode implements ErrorCode {
    POSSIBLE_DUPLICATE(HttpStatus.CONFLICT,
            "Another employee has a matching name or work email. Provide a duplicateReason to confirm.");

    private final HttpStatus status;
    private final String defaultMessage;

    EmployeeErrorCode(HttpStatus status, String defaultMessage) {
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
