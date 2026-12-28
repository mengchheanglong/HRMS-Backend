package com.kit.hrms.modules.integration.service;

import com.kit.hrms.modules.integration.entity.ServiceProblemCode;

/** Exception mapped to application/problem+json on /api/v1/hrms/** endpoints. */
public class ServiceApiException extends RuntimeException {

    private final ServiceProblemCode code;
    private final Long retryAfterSeconds;

    public ServiceApiException(ServiceProblemCode code) {
        this(code, code.defaultDetail(), null);
    }

    public ServiceApiException(ServiceProblemCode code, String detail) {
        this(code, detail, null);
    }

    public ServiceApiException(ServiceProblemCode code, String detail, Long retryAfterSeconds) {
        super(detail != null ? detail : code.defaultDetail());
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public ServiceProblemCode code() {
        return code;
    }

    public Long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
