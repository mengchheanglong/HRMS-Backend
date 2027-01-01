package com.kit.hrms.modules.lifecycle.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum LifecycleErrorCode implements ErrorCode {
    CHECKLIST_IN_PROGRESS(HttpStatus.CONFLICT, "A checklist of this type is already in progress for this employee."),
    DEPARTURE_EXISTS(HttpStatus.CONFLICT, "A planned departure already exists for this employee."),
    CLEARANCE_BLOCKED(HttpStatus.CONFLICT, "Exit clearance cannot be completed until all tasks are finished and all equipment is returned."),
    EQUIPMENT_RETURNED(HttpStatus.CONFLICT, "This equipment item has already been returned."),
    NO_DEFAULT_TEMPLATE(HttpStatus.UNPROCESSABLE_CONTENT, "No checklist template was specified and no default template exists.");

    private final HttpStatus status;
    private final String defaultMessage;

    LifecycleErrorCode(HttpStatus status, String defaultMessage) {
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
