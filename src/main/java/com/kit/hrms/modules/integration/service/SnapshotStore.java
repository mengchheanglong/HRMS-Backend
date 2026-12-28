package com.kit.hrms.modules.integration.service;

import com.kit.hrms.modules.integration.dto.ServicePageResponse;
import com.kit.hrms.modules.integration.entity.ServiceOperation;
import com.kit.hrms.modules.integration.entity.ServiceProblemCode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Persists REPEATABLE READ snapshots and opaque cursors for service API pagination (IR-HRMS-03).
 * Snapshots live 10 minutes without extension; cursors are retained up to 70 minutes so
 * expired cursors return 409 SNAPSHOT_EXPIRED before becoming 400 INVALID_CURSOR at 70 minutes.
 */
@Service
public class SnapshotStore {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_LIVE_SNAPSHOTS_PER_CALLER = 10;
    public static final Duration LIVE_TTL = Duration.ofMinutes(10);
    public static final Duration CURSOR_RETENTION = Duration.ofMinutes(70);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public SnapshotStore(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    public <T> ServicePageResponse<T> createSnapshot(ServicePrincipal caller, ServiceOperation operation,
            int pageSize, List<T> allItems) {
        try {
            Instant now = clock.instant();
            enforceRateLimit(caller.principalId(), now);

            String snapshotId = generateSnapshotId();
            String rowsJson = json.writeValueAsString(allItems);

            jdbc.sql("""
                    insert into integration_snapshots (id, snapshot_id, operation, caller, page_size, snapshot_at, rows)
                    values (:id, :snapshotId, :operation, :caller, :pageSize, :snapshotAt, cast(:rows as jsonb))
                    """)
                    .param("id", UUID.randomUUID())
                    .param("snapshotId", snapshotId)
                    .param("operation", operation.name())
                    .param("caller", caller.principalId())
                    .param("pageSize", pageSize)
                    .param("snapshotAt", now.atOffset(ZoneOffset.UTC))
                    .param("rows", rowsJson)
                    .update();

            return buildPage(snapshotId, now, pageSize, 0, allItems, now);
        } catch (DataAccessException ex) {
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Snapshot store is unavailable.");
        }
    }

    public <T> ServicePageResponse<T> readPage(ServicePrincipal caller, ServiceOperation operation,
            String cursorToken, Integer requestedPageSize, Class<T> itemType) {
        try {
            String tokenHash = ServiceCredentialRegistry.sha256Hex(cursorToken);
            Optional<CursorSnapshotRow> rowOpt = jdbc.sql("""
                    select c.position, s.snapshot_id, s.operation, s.caller, s.page_size, s.snapshot_at, s.rows::text as rows
                    from integration_cursors c
                    join integration_snapshots s on s.snapshot_id = c.snapshot_id
                    where c.token_hash = :tokenHash
                    """)
                    .param("tokenHash", tokenHash)
                    .query((rs, rowNum) -> new CursorSnapshotRow(
                            rs.getInt("position"),
                            rs.getString("snapshot_id"),
                            ServiceOperation.valueOf(rs.getString("operation")),
                            rs.getString("caller"),
                            rs.getInt("page_size"),
                            rs.getObject("snapshot_at", java.time.OffsetDateTime.class).toInstant(),
                            rs.getString("rows")))
                    .optional();

            if (rowOpt.isEmpty()) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_CURSOR);
            }
            CursorSnapshotRow row = rowOpt.get();
            if (!row.caller().equals(caller.principalId()) || row.operation() != operation) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_CURSOR);
            }

            Instant now = clock.instant();
            Duration age = Duration.between(row.snapshotAt(), now);
            // From 70 minutes the cursor is unknown (Rule 3).
            if (!age.minus(CURSOR_RETENTION).isNegative()) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_CURSOR);
            }

            // Check #6: changed pageSize with a cursor
            if (requestedPageSize != null && requestedPageSize != row.pageSize()) {
                throw new ServiceApiException(ServiceProblemCode.INVALID_QUERY,
                        "pageSize cannot be changed when using a cursor.");
            }

            // Check #8: snapshot 10 to under 70 minutes old
            if (!age.minus(LIVE_TTL).isNegative()) {
                throw new ServiceApiException(ServiceProblemCode.SNAPSHOT_EXPIRED);
            }

            List<T> allItems = json.readValue(row.rowsJson(),
                    json.getTypeFactory().constructCollectionType(List.class, itemType));
            return buildPage(row.snapshotId(), row.snapshotAt(), row.pageSize(), row.position(), allItems, now);
        } catch (DataAccessException ex) {
            throw new ServiceApiException(ServiceProblemCode.DEPENDENCY_UNAVAILABLE,
                    "Snapshot store is unavailable.");
        }
    }

    /** Removes snapshots (and cascaded cursors) once they reach 70 minutes old. */
    @Scheduled(fixedDelayString = "PT10M")
    @Transactional
    public int purgeExpiredSnapshots() {
        Instant cutoff = clock.instant().minus(CURSOR_RETENTION);
        return jdbc.sql("delete from integration_snapshots where snapshot_at <= :cutoff")
                .param("cutoff", cutoff.atOffset(ZoneOffset.UTC))
                .update();
    }

    private void enforceRateLimit(String caller, Instant now) {
        Instant liveCutoff = now.minus(LIVE_TTL);
        List<Instant> liveSnapshots = jdbc.sql("""
                select snapshot_at from integration_snapshots
                where caller = :caller and snapshot_at > :cutoff
                order by snapshot_at asc
                """)
                .param("caller", caller)
                .param("cutoff", liveCutoff.atOffset(ZoneOffset.UTC))
                .query((rs, rowNum) -> rs.getObject("snapshot_at", java.time.OffsetDateTime.class).toInstant())
                .list();
        if (liveSnapshots.size() >= MAX_LIVE_SNAPSHOTS_PER_CALLER) {
            Instant oldestExpiresAt = liveSnapshots.getFirst().plus(LIVE_TTL);
            long retryAfter = Math.max(1L, Duration.between(now, oldestExpiresAt).toSeconds());
            throw new ServiceApiException(ServiceProblemCode.RATE_LIMITED,
                    "Maximum number of live snapshots reached for this caller.", retryAfter);
        }
    }

    private <T> ServicePageResponse<T> buildPage(String snapshotId, Instant snapshotAt, int pageSize,
            int position, List<T> allItems, Instant now) {
        int start = Math.min(position, allItems.size());
        int end = Math.min(start + pageSize, allItems.size());
        List<T> pageItems = allItems.subList(start, end);
        String nextCursor = null;
        if (end < allItems.size()) {
            nextCursor = createCursor(snapshotId, end, now);
        }
        return new ServicePageResponse<>(snapshotId, snapshotAt, List.copyOf(pageItems), nextCursor);
    }

    private String createCursor(String snapshotId, int nextPosition, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String tokenHash = ServiceCredentialRegistry.sha256Hex(token);
        jdbc.sql("""
                insert into integration_cursors (id, token_hash, snapshot_id, position, created_at)
                values (:id, :tokenHash, :snapshotId, :position, :createdAt)
                """)
                .param("id", UUID.randomUUID())
                .param("tokenHash", tokenHash)
                .param("snapshotId", snapshotId)
                .param("position", nextPosition)
                .param("createdAt", now.atOffset(ZoneOffset.UTC))
                .update();
        return token;
    }

    private static String generateSnapshotId() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return "snap_" + HexFormat.of().formatHex(bytes);
    }

    private record CursorSnapshotRow(
            int position,
            String snapshotId,
            ServiceOperation operation,
            String caller,
            int pageSize,
            Instant snapshotAt,
            String rowsJson) {
    }
}
