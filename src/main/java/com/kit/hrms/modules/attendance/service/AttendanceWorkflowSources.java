package com.kit.hrms.modules.attendance.service;

import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.common.workflow.DecisionSource;
import com.kit.hrms.common.workflow.DecisionType;
import com.kit.hrms.common.workflow.PendingDecisionRef;
import com.kit.hrms.common.workflow.RouteTarget;
import com.kit.hrms.modules.organization.api.DecisionRoute;
import com.kit.hrms.modules.organization.api.DecisionRouter;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class AttendanceWorkflowSources implements DecisionSource, AttentionSource {

    private final JdbcClient jdbc;
    private final DecisionRouter decisionRouter;
    private final Clock clock;

    AttendanceWorkflowSources(JdbcClient jdbc, DecisionRouter decisionRouter, Clock clock) {
        this.jdbc = jdbc;
        this.decisionRouter = decisionRouter;
        this.clock = clock;
    }

    @Override
    public List<PendingDecisionRef> pendingFor(UUID supervisorEmployeeId, boolean hr, boolean confidentialAllowed) {
        List<PendingRow> rows = jdbc.sql("""
                select id, employee_id, work_date, submitted_at
                from attendance_corrections
                where state = 'PENDING'
                order by submitted_at asc
                """)
                .query((rs, i) -> new PendingRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("employee_id", UUID.class),
                        rs.getDate("work_date").toLocalDate(),
                        rs.getTimestamp("submitted_at").toInstant()))
                .list();

        List<PendingDecisionRef> out = new ArrayList<>();
        for (PendingRow r : rows) {
            DecisionRoute route = decisionRouter.route(r.employeeId(), false);
            boolean forSup = supervisorEmployeeId != null
                    && route.target() == RouteTarget.SUPERVISOR
                    && supervisorEmployeeId.equals(route.supervisorEmployeeId());
            boolean forHr = hr && route.target() == RouteTarget.HR;
            if (forSup || forHr) {
                out.add(new PendingDecisionRef(DecisionType.ATTENDANCE_CORRECTION, r.id(), r.employeeId(),
                        r.workDate(), r.workDate(), r.submittedAt(), route.target(), route.reason()));
            }
        }
        return out;
    }

    @Override
    public List<AttentionItemRef> items(AttentionQuery query) {
        if (!query.permissions().contains(Permissions.REPORT_HR)
                && !query.permissions().contains(Permissions.SCHEDULE_MANAGE)
                && !query.permissions().contains(Permissions.ATTENDANCE_CORRECT)) {
            return List.of();
        }
        LocalDate today = LocalDate.now(clock);
        List<AttentionItemRef> out = new ArrayList<>();

        // Active registered employees with no schedule assignment covering today
        jdbc.sql("""
                select e.id
                from employees e
                where e.record_state = 'REGISTERED' and e.status = 'ACTIVE'
                  and (cast(:empId as uuid) is null or e.id = :empId)
                  and not exists (
                      select 1 from schedule_assignments sa
                      where sa.employee_id = e.id
                        and sa.valid_from <= :today
                        and (sa.valid_to is null or sa.valid_to >= :today)
                  )
                """)
                .param("empId", query.employeeId())
                .param("today", today)
                .query(UUID.class)
                .list()
                .forEach(eid -> out.add(new AttentionItemRef(AttentionKind.NO_SCHEDULE, eid, null, "/schedules")));

        // Pending attendance corrections
        jdbc.sql("""
                select id, employee_id
                from attendance_corrections
                where state = 'PENDING'
                  and (cast(:empId as uuid) is null or employee_id = :empId)
                """)
                .param("empId", query.employeeId())
                .query((rs, i) -> new AttentionItemRef(
                        AttentionKind.PENDING_CORRECTION,
                        rs.getObject("employee_id", UUID.class),
                        null,
                        "/attendance/corrections"))
                .list()
                .forEach(out::add);

        return out;
    }

    private record PendingRow(UUID id, UUID employeeId, LocalDate workDate, Instant submittedAt) {}
}
