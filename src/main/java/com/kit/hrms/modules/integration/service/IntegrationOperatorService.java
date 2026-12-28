package com.kit.hrms.modules.integration.service;

import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.modules.integration.dto.IntegrationAccessLogResponse;
import com.kit.hrms.modules.integration.dto.IntegrationStatusResponse;
import com.kit.hrms.modules.integration.dto.IntegrationStatusResponse.ConsumerStatus;
import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only operator queries for service API status and access logs (IR-HRMS-11). */
@Service
@Transactional(readOnly = true)
public class IntegrationOperatorService {

    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Phnom_Penh");

    private final JdbcClient jdbc;
    private final ServiceCredentialRegistry credentialRegistry;

    public IntegrationOperatorService(JdbcClient jdbc, ServiceCredentialRegistry credentialRegistry) {
        this.jdbc = jdbc;
        this.credentialRegistry = credentialRegistry;
    }

    public IntegrationStatusResponse getStatus() {
        List<CallerStats> rows = jdbc.sql("""
                select caller,
                       max(occurred_at) filter (where http_status = 200) as last_success_at,
                       count(*) as total_requests,
                       count(*) filter (where http_status = 200) as successful_requests,
                       count(*) filter (where http_status >= 400) as failed_requests
                from integration_access_log
                where caller is not null
                group by caller
                """)
                .query((rs, rowNum) -> {
                    OffsetDateTime lastOk = rs.getObject("last_success_at", OffsetDateTime.class);
                    return new CallerStats(
                            rs.getString("caller"),
                            lastOk == null ? null : lastOk.toInstant(),
                            rs.getLong("total_requests"),
                            rs.getLong("successful_requests"),
                            rs.getLong("failed_requests"));
                })
                .list();

        Map<ServiceConsumer, MutableCounter> counters = new EnumMap<>(ServiceConsumer.class);
        for (ServiceConsumer consumer : ServiceConsumer.values()) {
            counters.put(consumer, new MutableCounter());
        }
        for (CallerStats row : rows) {
            credentialRegistry.consumerForPrincipal(row.caller()).ifPresent(consumer -> {
                MutableCounter c = counters.get(consumer);
                c.total += row.totalRequests();
                c.successful += row.successfulRequests();
                c.failed += row.failedRequests();
                if (row.lastSuccessAt() != null
                        && (c.lastSuccessAt == null || row.lastSuccessAt().isAfter(c.lastSuccessAt))) {
                    c.lastSuccessAt = row.lastSuccessAt();
                }
            });
        }

        List<ConsumerStatus> consumers = List.of(ServiceConsumer.AMS, ServiceConsumer.LMS).stream()
                .map(consumer -> {
                    MutableCounter c = counters.get(consumer);
                    return new ConsumerStatus(consumer, c.lastSuccessAt, c.total, c.successful, c.failed);
                })
                .toList();
        return new IntegrationStatusResponse(consumers);
    }

    public PagedResponse<IntegrationAccessLogResponse> searchAccessLog(
            String correlationId,
            String caller,
            String operation,
            Integer httpStatus,
            LocalDate from,
            LocalDate to,
            Pageable pageable) {

        OffsetDateTime fromInstant = from == null ? null
                : from.atStartOfDay(CAMPUS_ZONE).toInstant().atOffset(ZoneOffset.UTC);
        OffsetDateTime toExclusive = to == null ? null
                : to.plusDays(1).atStartOfDay(CAMPUS_ZONE).toInstant().atOffset(ZoneOffset.UTC);

        String where = """
                where (cast(:correlationId as varchar) is null or correlation_id = :correlationId)
                  and (cast(:caller as varchar) is null or caller = :caller)
                  and (cast(:operation as varchar) is null or operation = :operation)
                  and (cast(:httpStatus as integer) is null or http_status = :httpStatus)
                  and (cast(:fromInstant as timestamptz) is null or occurred_at >= :fromInstant)
                  and (cast(:toExclusive as timestamptz) is null or occurred_at < :toExclusive)
                """;

        long total = jdbc.sql("select count(*) from integration_access_log " + where)
                .param("correlationId", blankToNull(correlationId))
                .param("caller", blankToNull(caller))
                .param("operation", blankToNull(operation))
                .param("httpStatus", httpStatus)
                .param("fromInstant", fromInstant)
                .param("toExclusive", toExclusive)
                .query(Long.class)
                .single();

        String direction = "desc";
        Sort.Order occurredOrder = pageable.getSort().getOrderFor("occurredAt");
        if (occurredOrder != null && occurredOrder.isAscending()) {
            direction = "asc";
        }

        List<IntegrationAccessLogResponse> items = jdbc.sql("""
                select id, occurred_at, caller, operation, correlation_id,
                       http_status, code, snapshot_id, record_count, duration_ms
                from integration_access_log
                """ + where + " order by occurred_at " + direction + ", id asc limit :limit offset :offset")
                .param("correlationId", blankToNull(correlationId))
                .param("caller", blankToNull(caller))
                .param("operation", blankToNull(operation))
                .param("httpStatus", httpStatus)
                .param("fromInstant", fromInstant)
                .param("toExclusive", toExclusive)
                .param("limit", pageable.getPageSize())
                .param("offset", pageable.getOffset())
                .query((rs, rowNum) -> new IntegrationAccessLogResponse(
                        rs.getObject("id", UUID.class),
                        rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                        rs.getString("caller"),
                        rs.getString("operation"),
                        rs.getString("correlation_id"),
                        rs.getInt("http_status"),
                        rs.getString("code"),
                        rs.getString("snapshot_id"),
                        rs.getInt("record_count"),
                        rs.getInt("duration_ms")))
                .list();

        return PagedResponse.of(new PageImpl<>(items, pageable, total));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private record CallerStats(
            String caller,
            Instant lastSuccessAt,
            long totalRequests,
            long successfulRequests,
            long failedRequests) {
    }

    private static final class MutableCounter {
        Instant lastSuccessAt;
        long total;
        long successful;
        long failed;
    }
}
