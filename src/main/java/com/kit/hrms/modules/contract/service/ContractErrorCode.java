package com.kit.hrms.modules.contract.service;

import com.kit.hrms.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum ContractErrorCode implements ErrorCode {
    CONTRACT_OVERLAP(HttpStatus.CONFLICT, "This contract overlaps with another current contract for the employee."),
    SUCCESSOR_EXISTS(HttpStatus.CONFLICT, "This contract already has a successor."),
    APPOINTMENT_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT, "The appointment does not belong to this employee.");

    private final HttpStatus status;
    private final String defaultMessage;

    ContractErrorCode(HttpStatus status, String defaultMessage) {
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
