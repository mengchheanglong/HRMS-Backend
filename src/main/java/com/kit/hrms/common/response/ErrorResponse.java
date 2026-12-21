package com.kit.hrms.common.response;

import com.kit.hrms.common.exception.ErrorCode;
import java.time.Instant;
import java.util.List;

public record ErrorResponse(ErrorBody error) {

    public static ErrorResponse of(ErrorCode code, String message, List<FieldErrorDetail> fieldErrors,
            String requestId, Instant timestamp) {
        return new ErrorResponse(new ErrorBody(code.name(), message, fieldErrors, requestId, timestamp));
    }

    public record ErrorBody(String code, String message, List<FieldErrorDetail> fieldErrors,
            String requestId, Instant timestamp) {
    }
}
