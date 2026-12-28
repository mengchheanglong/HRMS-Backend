package com.kit.hrms.modules.integration.dto;

import com.kit.hrms.modules.integration.entity.ServiceProblemCode;

/** RFC 9457 Problem Details body for /api/v1/hrms/* errors (IR-HRMS-01). */
public record ServiceProblemDetail(
        String type,
        String title,
        int status,
        String detail,
        String code,
        String correlationId) {

    public static ServiceProblemDetail of(ServiceProblemCode code, String detail, String correlationId) {
        return new ServiceProblemDetail(
                code.type(),
                code.title(),
                code.status().value(),
                detail != null ? detail : code.defaultDetail(),
                code.name(),
                correlationId);
    }
}
