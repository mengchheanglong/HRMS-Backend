package com.kit.hrms.common.exception;

import org.springframework.http.HttpStatus;

/** Implemented by {@link CommonErrorCode} and by one enum per module for its own codes. */
public interface ErrorCode {

    /** Stable value that clients decide on. Enums provide it. */
    String name();

    HttpStatus status();

    String defaultMessage();
}
