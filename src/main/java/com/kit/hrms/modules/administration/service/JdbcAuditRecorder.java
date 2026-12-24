package com.kit.hrms.modules.administration.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.config.RequestIdFilter;
import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
class JdbcAuditRecorder implements AuditRecorder {

    private static final Set<String> SECRETS = Set.of("password", "token", "hash", "secret");
    private static final Set<String> NAMES_ONLY = Set.of("compensation.", "payroll.", "contract.");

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
                insert into audit_events (id, occurred_at, actor_user_id, actor_name, category, action, record_type,
                    record_id, record_revision, subject_employee_id, outcome, changes, reason_category, correlation_id)
                values (:id, :occurredAt, :actorUserId, :actorName, :category, :action, :recordType,
                    :recordId, :recordRevision, :subjectEmployeeId, :outcome, cast(:changes as jsonb),
                    :reasonCategory, :correlationId)
                """)
                .param("id", UUID.randomUUID())
                .param("occurredAt", clock.instant().atOffset(ZoneOffset.UTC))
                .param("actorUserId", actor == null ? null : actor.userId())
                .param("actorName", actor == null ? null : actor.username())
                .param("category", entry.category().name())
                .param("action", entry.action())
                .param("recordType", entry.recordType())
                .param("recordId", entry.recordId())
                .param("recordRevision", entry.recordRevision())
                .param("subjectEmployeeId", entry.subjectEmployeeId())
                .param("outcome", entry.outcome().name())
                .param("changes", json.writeValueAsString(clean(entry)))
                .param("reasonCategory", entry.reasonCategory())
                .param("correlationId", RequestIdFilter.currentRequestId())
                .update();
    }

    /** Second guard: secrets are dropped, and pay and contract events keep field names without values. */
    static List<FieldChange> clean(AuditEntry entry) {
        boolean namesOnly = NAMES_ONLY.stream().anyMatch(entry.action()::startsWith);
        return entry.changes().stream()
                .filter(change -> SECRETS.stream().noneMatch(change.field().toLowerCase(Locale.ROOT)::contains))
                .map(change -> namesOnly ? FieldChange.nameOnly(change.field()) : change)
                .toList();
    }
}
