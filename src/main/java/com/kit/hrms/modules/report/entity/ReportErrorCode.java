package com.kit.hrms.modules.report.entity;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ReportErrorCode implements ErrorCode {
    DATE_RANGE_TOO_LONG(HttpStatus.UNPROCESSABLE_CONTENT, "The attendance report period may not exceed 92 days."),
    PERIOD_NOT_CLOSED(HttpStatus.UNPROCESSABLE_CONTENT, "The attendance report period must end yesterday or earlier."),
    EXPORT_TOO_LARGE(HttpStatus.UNPROCESSABLE_CONTENT, "The export exceeds the maximum allowed number of rows.");

    private final HttpStatus status;
    private final String defaultMessage;

    ReportErrorCode(HttpStatus status, String defaultMessage) {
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
