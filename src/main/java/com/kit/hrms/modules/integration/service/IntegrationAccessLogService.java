package com.kit.hrms.modules.integration.service;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records every service API request in integration_access_log (IR-HRMS-11)
 * and audits denied service access (401/403) without ever storing credentials, names, or emails.
 */
@Service
public class IntegrationAccessLogService {

    private static final Logger log = LoggerFactory.getLogger(IntegrationAccessLogService.class);

    private final JdbcClient jdbc;
    private final AuditRecorder auditRecorder;
    private final Clock clock;

    public IntegrationAccessLogService(JdbcClient jdbc, AuditRecorder auditRecorder, Clock clock) {
        this.jdbc = jdbc;
        this.auditRecorder = auditRecorder;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AccessLogRecord entry) {
        try {
            UUID id = UUID.randomUUID();
            jdbc.sql("""
                    insert into integration_access_log (
                        id, occurred_at, caller, operation, correlation_id,
                        http_status, code, snapshot_id, record_count, duration_ms
                    ) values (
                        :id, :occurredAt, :caller, :operation, :correlationId,
                        :httpStatus, :code, :snapshotId, :recordCount, :durationMs
                    )
                    """)
                    .param("id", id)
                    .param("occurredAt", clock.instant().atOffset(ZoneOffset.UTC))
                    .param("caller", entry.caller())
                    .param("operation", truncate(entry.operation(), 80))
                    .param("correlationId", truncate(entry.correlationId(), 64))
                    .param("httpStatus", entry.httpStatus())
                    .param("code", entry.code())
                    .param("snapshotId", entry.snapshotId())
                    .param("recordCount", entry.recordCount())
                    .param("durationMs", entry.durationMs())
                    .update();

            if (entry.httpStatus() == 401 || entry.httpStatus() == 403) {
                auditRecorder.record(new AuditEntry(
                        AuditCategory.TECHNICAL,
                        "integration.access_denied",
                        "SERVICE_API",
                        id,
                        null,
                        null,
                        AuditOutcome.DENIED,
                        List.of(
                                new FieldChange("operation", null, truncate(entry.operation(), 80)),
                                new FieldChange("caller", null, entry.caller()),
                                new FieldChange("httpStatus", null, entry.httpStatus()),
                                new FieldChange("correlationId", null, truncate(entry.correlationId(), 64))),
                        entry.code()));
            }
        } catch (DataAccessException ex) {
            // Never mask the original service API response (especially 503 during a DB outage).
            log.warn("Could not write integration access log: {}", ex.getClass().getSimpleName());
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public record AccessLogRecord(
            String caller,
            String operation,
            String correlationId,
            int httpStatus,
            String code,
            String snapshotId,
            int recordCount,
            int durationMs) {
    }
}
