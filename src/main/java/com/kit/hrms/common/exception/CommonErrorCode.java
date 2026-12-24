package com.kit.hrms.common.exception;

import org.springframework.http.HttpStatus;

/** Codes shared by every module. See docs/api-conventions.md, section 4. */
public enum CommonErrorCode implements ErrorCode {
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "The request could not be read."),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Sign in to continue."),
    SESSION_REVOKED(HttpStatus.UNAUTHORIZED, "Your session has ended. Sign in again."),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "You do not have access to this action."),
    PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN, "Change your temporary password first."),
    NO_EMPLOYEE_PROFILE(HttpStatus.FORBIDDEN, "This account is not linked to an employee."),
    EMPLOYMENT_NOT_ACTIVE(HttpStatus.FORBIDDEN, "Your employment is not active, so HRMS is closed for this account."),
    SELF_ACTION_FORBIDDEN(HttpStatus.FORBIDDEN, "You cannot do this for your own record."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "The record was not found."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "This method is not supported here."),
    STALE_VERSION(HttpStatus.CONFLICT, "Someone else changed this record. Reload it and try again."),
    INVALID_STATE(HttpStatus.CONFLICT, "This action is not allowed in the current status."),
    DUPLICATE(HttpStatus.CONFLICT, "This value is already used."),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "The file is too large."),
    FILE_TYPE_NOT_ALLOWED(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "This file type is not allowed."),
    VALIDATION_FAILED(HttpStatus.UNPROCESSABLE_CONTENT, "Some fields are not valid."),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again later."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong. Try again later.");

    private final HttpStatus status;
    private final String defaultMessage;

    CommonErrorCode(HttpStatus status, String defaultMessage) {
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
