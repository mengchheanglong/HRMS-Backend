package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum AuthErrorCode implements ErrorCode {
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "The username or password is incorrect, or the account is locked."),
    EMPLOYEE_ALREADY_LINKED(HttpStatus.CONFLICT, "This employee is already linked to an account."),
    LAST_OPERATOR(HttpStatus.CONFLICT, "At least one active technical operator is required."),
    ROLE_COMBINATION_INVALID(HttpStatus.UNPROCESSABLE_CONTENT, "HR add-on roles require the HR officer role."),
    PASSWORD_POLICY(HttpStatus.UNPROCESSABLE_CONTENT, "The new password does not meet the policy.");

    private final HttpStatus status;
    private final String defaultMessage;

    AuthErrorCode(HttpStatus status, String defaultMessage) {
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
