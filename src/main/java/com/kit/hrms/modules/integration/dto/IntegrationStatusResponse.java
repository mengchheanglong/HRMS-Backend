package com.kit.hrms.modules.integration.dto;

import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import java.time.Instant;
import java.util.List;

/** Operator view of service API consumers (IR-HRMS-11). Never includes credentials or secrets. */
public record IntegrationStatusResponse(List<ConsumerStatus> consumers) {

    public record ConsumerStatus(
            ServiceConsumer consumer,
            Instant lastSuccessfulReadAt,
            long totalRequests,
            long successfulRequests,
            long failedRequests) {
    }
}
