package com.kit.hrms.common.exception;

import com.kit.hrms.common.response.FieldErrorDetail;
import java.util.List;

/** Any expected failure. The handler turns it into the standard error body. */
public class AppException extends RuntimeException {

    private final transient ErrorCode code;
    private final transient List<FieldErrorDetail> fieldErrors;

    public AppException(ErrorCode code) {
        this(code, code.defaultMessage(), List.of());
    }

    public AppException(ErrorCode code, String message) {
        this(code, message, List.of());
    }

    public AppException(ErrorCode code, String message, List<FieldErrorDetail> fieldErrors) {
        super(message);
        this.code = code;
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public ErrorCode code() {
        return code;
    }

    public List<FieldErrorDetail> fieldErrors() {
        return fieldErrors;
    }
}
