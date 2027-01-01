package com.kit.hrms.modules.administration.entity;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum AdministrationErrorCode implements ErrorCode {
    SETTING_VALUE_INVALID(HttpStatus.UNPROCESSABLE_CONTENT, "The setting value is not valid for its type or range.");

    private final HttpStatus status;
    private final String defaultMessage;

    AdministrationErrorCode(HttpStatus status, String defaultMessage) {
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
