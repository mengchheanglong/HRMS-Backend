package com.kit.hrms.modules.integration.dto;

import java.time.Instant;
import java.util.UUID;

/** One row from integration_access_log (IR-HRMS-11). Never contains credentials, names, or emails. */
public record IntegrationAccessLogResponse(
        UUID id,
        Instant occurredAt,
        String caller,
        String operation,
        String correlationId,
        int httpStatus,
        String code,
        String snapshotId,
        int recordCount,
        int durationMs) {
}
