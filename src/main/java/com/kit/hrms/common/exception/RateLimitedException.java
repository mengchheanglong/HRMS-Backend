package com.kit.hrms.common.exception;

import java.time.Duration;

public class RateLimitedException extends AppException {

    private final long retryAfterSeconds;

    public RateLimitedException(Duration retryAfter) {
        super(CommonErrorCode.RATE_LIMITED);
        this.retryAfterSeconds = Math.max(1, retryAfter.toSeconds());
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
