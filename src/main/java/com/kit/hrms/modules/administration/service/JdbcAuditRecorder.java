package com.kit.hrms.modules.administration.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.config.RequestIdFilter;
import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
class JdbcAuditRecorder implements AuditRecorder {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final CurrentUser currentUser;
    private final Clock clock;

    JdbcAuditRecorder(JdbcClient jdbc, JsonMapper json, CurrentUser currentUser, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    /** Mandatory, so that a change and its audit event are saved together or not at all. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEntry entry) {
        AuthenticatedUser actor = currentUser.findUserId().map(id -> currentUser.get()).orElse(null);
        jdbc.sql("""
                insert into audit_events (id, occurred_at, actor_user_id, actor_name, action, record_type, record_id,
                    subject_employee_id, before, after, reason, request_id)
                values (:id, :occurredAt, :actorUserId, :actorName, :action, :recordType, :recordId,
                    :subjectEmployeeId, cast(:before as jsonb), cast(:after as jsonb), :reason, :requestId)
                """)
                .param("id", UUID.randomUUID())
                .param("occurredAt", clock.instant().atOffset(ZoneOffset.UTC))
                .param("actorUserId", actor == null ? null : actor.userId())
                .param("actorName", actor == null ? null : actor.username())
                .param("action", entry.action())
                .param("recordType", entry.recordType())
                .param("recordId", entry.recordId())
                .param("subjectEmployeeId", entry.subjectEmployeeId())
                .param("before", json.writeValueAsString(clean(entry.action(), entry.before())))
                .param("after", json.writeValueAsString(clean(entry.action(), entry.after())))
                .param("reason", entry.reason())
                .param("requestId", RequestIdFilter.currentRequestId())
                .update();
    }

    /** Second guard: secrets are dropped, and pay events keep field names without values. */
    static Map<String, Object> clean(String action, Map<String, Object> values) {
        boolean pay = action.startsWith("compensation.") || action.startsWith("payroll.");
        Map<String, Object> result = new LinkedHashMap<>();
        if (values != null) {
            values.forEach((field, value) -> {
                String name = field.toLowerCase(Locale.ROOT);
                if (Stream.of("password", "token", "hash", "secret").noneMatch(name::contains)) {
                    result.put(field, pay ? "changed" : value);
                }
            });
        }
        return result;
    }
}
