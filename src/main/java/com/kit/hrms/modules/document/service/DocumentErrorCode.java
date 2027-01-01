package com.kit.hrms.modules.document.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum DocumentErrorCode implements ErrorCode {
    FILE_EMPTY(HttpStatus.UNPROCESSABLE_CONTENT, "The file is empty."),
    CLASSIFICATION_NOT_ALLOWED(HttpStatus.UNPROCESSABLE_CONTENT, "This classification or category change is not allowed.");

    private final HttpStatus status;
    private final String defaultMessage;

    DocumentErrorCode(HttpStatus status, String defaultMessage) {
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
