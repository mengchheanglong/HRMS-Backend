package com.kit.hrms.common.exception;

/** Used when a record does not exist or is outside the caller's scope. */
public class ResourceNotFoundException extends AppException {

    public ResourceNotFoundException() {
        super(CommonErrorCode.NOT_FOUND);
    }
}
