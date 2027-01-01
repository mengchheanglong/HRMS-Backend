package com.kit.hrms.modules.administration.service;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.administration.dto.AuditEventResponse;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Read-only audit log search and detail (XR-HRMS-07). */
@Service
@Transactional(readOnly = true)
public class AuditLogService {

    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Phnom_Penh");

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final CurrentUser currentUser;
    private final JsonMapper json;

    public AuditLogService(JdbcClient jdbc, EmployeeLookup employeeLookup, CurrentUser currentUser, JsonMapper json) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.currentUser = currentUser;
        this.json = json;
    }

    public PagedResponse<AuditEventResponse> search(
            LocalDate from,
            LocalDate to,
            UUID actorUserId,
            String action,
            String recordType,
            UUID recordId,
            UUID subjectEmployeeId,
            String correlationId,
            Pageable pageable) {
        List<String> categories = permittedCategories();
        if (categories.isEmpty()) {
            return PagedResponse.of(new PageImpl<>(List.of(), pageable, 0));
        }

        OffsetDateTime fromInstant = from == null ? null
                : from.atStartOfDay(CAMPUS_ZONE).toInstant().atOffset(ZoneOffset.UTC);
        OffsetDateTime toExclusive = to == null ? null
                : to.plusDays(1).atStartOfDay(CAMPUS_ZONE).toInstant().atOffset(ZoneOffset.UTC);

        String where = """
                where category in (:categories)
                  and (cast(:fromInstant as timestamptz) is null or occurred_at >= :fromInstant)
                  and (cast(:toExclusive as timestamptz) is null or occurred_at < :toExclusive)
                  and (cast(:actorUserId as uuid) is null or actor_user_id = :actorUserId)
                  and (cast(:action as varchar) is null or action = :action)
                  and (cast(:recordType as varchar) is null or record_type = :recordType)
                  and (cast(:recordId as uuid) is null or record_id = :recordId)
                  and (cast(:subjectEmployeeId as uuid) is null or subject_employee_id = :subjectEmployeeId)
                  and (cast(:correlationId as varchar) is null or correlation_id = :correlationId)
                """;

        long total = jdbc.sql("select count(*) from audit_events " + where)
                .param("categories", categories)
                .param("fromInstant", fromInstant)
                .param("toExclusive", toExclusive)
                .param("actorUserId", actorUserId)
                .param("action", blankToNull(action))
                .param("recordType", blankToNull(recordType))
                .param("recordId", recordId)
                .param("subjectEmployeeId", subjectEmployeeId)
                .param("correlationId", blankToNull(correlationId))
                .query(Long.class)
                .single();

        String direction = "desc";
        Sort.Order order = pageable.getSort().getOrderFor("occurredAt");
        if (order != null && order.isAscending()) {
            direction = "asc";
        }

        List<AuditRow> rows = jdbc.sql("""
                select id, occurred_at, actor_user_id, actor_service, actor_name, category, action,
                       record_type, record_id, record_revision, subject_employee_id, outcome,
                       reason_category, correlation_id, changes::text as changes_json
                from audit_events
                """ + where + " order by occurred_at " + direction + ", id asc limit :limit offset :offset")
                .param("categories", categories)
                .param("fromInstant", fromInstant)
                .param("toExclusive", toExclusive)
                .param("actorUserId", actorUserId)
                .param("action", blankToNull(action))
                .param("recordType", blankToNull(recordType))
                .param("recordId", recordId)
                .param("subjectEmployeeId", subjectEmployeeId)
                .param("correlationId", blankToNull(correlationId))
                .param("limit", pageable.getPageSize())
                .param("offset", pageable.getOffset())
                .query(AuditLogService::mapRow)
                .list();

        Set<UUID> empIds = new HashSet<>();
        for (AuditRow row : rows) {
            if (row.subjectEmployeeId() != null) {
                empIds.add(row.subjectEmployeeId());
            }
        }
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(empIds);

        List<AuditEventResponse> items = rows.stream()
                .map(row -> toResponse(row, employees, false))
                .toList();
        return PagedResponse.of(new PageImpl<>(items, pageable, total));
    }

    public AuditEventResponse get(UUID id) {
        List<String> categories = permittedCategories();
        if (categories.isEmpty()) {
            throw new ResourceNotFoundException();
        }
        AuditRow row = jdbc.sql("""
                select id, occurred_at, actor_user_id, actor_service, actor_name, category, action,
                       record_type, record_id, record_revision, subject_employee_id, outcome,
                       reason_category, correlation_id, changes::text as changes_json
                from audit_events
                where id = :id and category in (:categories)
                """)
                .param("id", id)
                .param("categories", categories)
                .query(AuditLogService::mapRow)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        Map<UUID, EmployeeRef> employees = row.subjectEmployeeId() == null ? Map.of()
                : employeeLookup.getAll(Set.of(row.subjectEmployeeId()));
        return toResponse(row, employees, true);
    }

    private List<String> permittedCategories() {
        List<String> categories = new ArrayList<>();
        if (currentUser.has(Permissions.AUDIT_READ_BUSINESS)) {
            categories.add(AuditCategory.BUSINESS.name());
        }
        if (currentUser.has(Permissions.AUDIT_READ_TECHNICAL)) {
            categories.add(AuditCategory.TECHNICAL.name());
        }
        return categories;
    }

    private AuditEventResponse toResponse(AuditRow row, Map<UUID, EmployeeRef> employees, boolean includeChanges) {
        Ref actor = row.actorUserId() == null ? null : new Ref(row.actorUserId(), row.actorName());
        Ref subject = null;
        if (row.subjectEmployeeId() != null) {
            EmployeeRef emp = employees.get(row.subjectEmployeeId());
            subject = new Ref(row.subjectEmployeeId(), emp != null ? emp.fullName() : row.subjectEmployeeId().toString());
        }
        List<FieldChange> changes = includeChanges ? parseChanges(row.changesJson()) : List.of();
        return new AuditEventResponse(
                row.id(),
                row.occurredAt(),
                actor,
                row.actorService(),
                row.category(),
                row.action(),
                row.recordType(),
                row.recordId(),
                row.recordRevision(),
                subject,
                row.outcome(),
                row.reasonCategory(),
                row.correlationId(),
                changes);
    }

    private List<FieldChange> parseChanges(String changesJson) {
        if (changesJson == null || changesJson.isBlank()) {
            return List.of();
        }
        return json.readValue(changesJson,
                json.getTypeFactory().constructCollectionType(List.class, FieldChange.class));
    }

    private static AuditRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        long rev = rs.getLong("record_revision");
        Long recordRevision = rs.wasNull() ? null : rev;
        return new AuditRow(
                rs.getObject("id", UUID.class),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                rs.getObject("actor_user_id", UUID.class),
                rs.getString("actor_service"),
                rs.getString("actor_name"),
                AuditCategory.valueOf(rs.getString("category")),
                rs.getString("action"),
                rs.getString("record_type"),
                rs.getObject("record_id", UUID.class),
                recordRevision,
                rs.getObject("subject_employee_id", UUID.class),
                AuditOutcome.valueOf(rs.getString("outcome")),
                rs.getString("reason_category"),
                rs.getString("correlation_id"),
                rs.getString("changes_json"));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private record AuditRow(
            UUID id,
            java.time.Instant occurredAt,
            UUID actorUserId,
            String actorService,
            String actorName,
            AuditCategory category,
            String action,
            String recordType,
            UUID recordId,
            Long recordRevision,
            UUID subjectEmployeeId,
            AuditOutcome outcome,
            String reasonCategory,
            String correlationId,
            String changesJson) {
    }
}
