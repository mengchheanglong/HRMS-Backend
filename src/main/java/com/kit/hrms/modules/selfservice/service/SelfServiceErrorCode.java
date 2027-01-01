package com.kit.hrms.modules.selfservice.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum SelfServiceErrorCode implements ErrorCode {
    REQUEST_ALREADY_TAKEN(HttpStatus.CONFLICT, "This request has already been taken by another officer."),
    NOT_ASSIGNED(HttpStatus.CONFLICT, "Only the assigned HR officer can complete or reject this request."),
    RESPONSE_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "Provide a response text, a file, or both."),
    TAKEOVER_REASON_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT, "A reason is required to take over this request.");

    private final HttpStatus status;
    private final String defaultMessage;

    SelfServiceErrorCode(HttpStatus status, String defaultMessage) {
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
