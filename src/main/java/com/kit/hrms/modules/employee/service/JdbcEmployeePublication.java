package com.kit.hrms.modules.employee.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.modules.employee.api.EmployeeProjectionSource;
import com.kit.hrms.modules.employee.api.EmployeePublication;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.PublishedChange;
import com.kit.hrms.modules.employee.api.PublishedEmployee;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Implements EmployeePublication and EmployeeProjectionSource against the employees table. */
@Component
class JdbcEmployeePublication implements EmployeePublication, EmployeeProjectionSource {

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;
    private final Clock clock;

    JdbcEmployeePublication(JdbcClient jdbc, CurrentUser currentUser, Clock clock) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Override
    public long publish(UUID employeeId, PublishedChange change) {
        EmpPubRow current = jdbc.sql("""
                select record_state, status, status_effective_date, department_id, position_id,
                       position_title, revision
                from employees where id = :id for update
                """)
                .param("id", employeeId)
                .query((rs, i) -> new EmpPubRow(
                        RecordState.valueOf(rs.getString("record_state")),
                        rs.getString("status") == null ? null : EmployeeStatus.valueOf(rs.getString("status")),
                        rs.getDate("status_effective_date") == null ? null
                                : rs.getDate("status_effective_date").toLocalDate(),
                        rs.getObject("department_id", UUID.class),
                        rs.getObject("position_id", UUID.class),
                        rs.getString("position_title"),
                        rs.getLong("revision")))
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        RecordState nextState = change.register() ? RecordState.REGISTERED : current.recordState();
        EmployeeStatus nextStatus = change.status() != null ? change.status() : current.status();
        LocalDate nextEffDate = change.statusEffectiveDate() != null
                ? change.statusEffectiveDate() : current.statusEffectiveDate();
        UUID nextDept = change.departmentId() != null ? change.departmentId() : current.departmentId();
        UUID nextPos = change.positionId() != null ? change.positionId() : current.positionId();
        String nextTitle = change.positionTitle() != null ? change.positionTitle() : current.positionTitle();

        boolean registeringNow = change.register() && current.recordState() == RecordState.DRAFT;
        boolean publishedChanged = !Objects.equals(current.status(), nextStatus)
                || !Objects.equals(current.statusEffectiveDate(), nextEffDate)
                || !Objects.equals(current.departmentId(), nextDept)
                || !Objects.equals(current.positionTitle(), nextTitle);

        long nextRevision = registeringNow ? 1L
                : (publishedChanged ? current.revision() + 1L : current.revision());
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                update employees
                set record_state = :recordState,
                    status = :status,
                    status_effective_date = :effDate,
                    department_id = :deptId,
                    position_id = :posId,
                    position_title = :posTitle,
                    revision = :revision,
                    wire_updated_at = case when :wireChanged then :now else wire_updated_at end,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where id = :id
                """)
                .param("recordState", nextState.name())
                .param("status", nextStatus == null ? null : nextStatus.name())
                .param("effDate", nextEffDate)
                .param("deptId", nextDept)
                .param("posId", nextPos)
                .param("posTitle", nextTitle)
                .param("revision", nextRevision)
                .param("wireChanged", registeringNow || publishedChanged)
                .param("now", now)
                .param("actor", currentUser.findUserId().orElse(null))
                .param("id", employeeId)
                .update();

        return nextRevision;
    }

    @Override
    public void positionTitleChanged(UUID positionId, String title) {
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update employees
                set position_title = :title,
                    revision = case when record_state = 'REGISTERED' then revision + 1 else revision end,
                    wire_updated_at = case when record_state = 'REGISTERED' then :now else wire_updated_at end,
                    updated_at = :now,
                    updated_by = :actor,
                    version = version + 1
                where position_id = :positionId and coalesce(position_title, '') <> :title
                """)
                .param("title", title)
                .param("now", now)
                .param("actor", currentUser.findUserId().orElse(null))
                .param("positionId", positionId)
                .update();
    }

    @Override
    public List<PublishedEmployee> capture() {
        return jdbc.sql("""
                select e.external_id, e.full_name, e.work_email, d.external_id as unit_id,
                       e.position_title, e.status, e.status_effective_date, e.revision, e.wire_updated_at
                from employees e
                left join departments d on d.id = e.department_id
                where e.record_state = 'REGISTERED'
                order by e.external_id asc
                """)
                .query((rs, i) -> new PublishedEmployee(
                        rs.getString("external_id"),
                        rs.getString("full_name"),
                        rs.getString("work_email"),
                        rs.getString("unit_id"),
                        rs.getString("position_title"),
                        rs.getString("status") == null ? null : EmployeeStatus.valueOf(rs.getString("status")),
                        rs.getDate("status_effective_date") == null ? null
                                : rs.getDate("status_effective_date").toLocalDate(),
                        rs.getLong("revision"),
                        rs.getObject("wire_updated_at", OffsetDateTime.class) == null ? null
                                : rs.getObject("wire_updated_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    private record EmpPubRow(RecordState recordState, EmployeeStatus status, LocalDate statusEffectiveDate,
            UUID departmentId, UUID positionId, String positionTitle, long revision) {
    }
}
