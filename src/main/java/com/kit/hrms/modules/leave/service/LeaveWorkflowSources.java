package com.kit.hrms.modules.leave.service;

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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class LeaveWorkflowSources implements DecisionSource, AttentionSource {

    private final JdbcClient jdbc;
    private final DecisionRouter decisionRouter;

    LeaveWorkflowSources(JdbcClient jdbc, DecisionRouter decisionRouter) {
        this.jdbc = jdbc;
        this.decisionRouter = decisionRouter;
    }

    @Override
    public List<PendingDecisionRef> pendingFor(UUID supervisorEmployeeId, boolean hr, boolean confidentialAllowed) {
        List<PendingDecisionRef> out = new ArrayList<>();

        record ReqRow(UUID id, UUID empId, LocalDate start, LocalDate end, Instant submittedAt, boolean conf) {}
        List<ReqRow> reqs = jdbc.sql("""
                select r.id, r.employee_id, r.start_date, r.end_date, r.submitted_at, lt.confidential
                from leave_requests r
                join leave_types lt on lt.id = r.leave_type_id
                where r.state = 'PENDING'
                order by r.submitted_at asc
                """).query((rs, i) -> new ReqRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date").toLocalDate(),
                rs.getTimestamp("submitted_at").toInstant(),
                rs.getBoolean("confidential"))).list();

        for (ReqRow r : reqs) {
            if (r.conf() && !confidentialAllowed) continue;
            DecisionRoute route = decisionRouter.route(r.empId(), r.conf());
            boolean forSup = !r.conf() && supervisorEmployeeId != null
                    && route.target() == RouteTarget.SUPERVISOR
                    && supervisorEmployeeId.equals(route.supervisorEmployeeId());
            boolean forHr = hr && route.target() == RouteTarget.HR;
            if (forSup || forHr) {
                out.add(new PendingDecisionRef(DecisionType.LEAVE, r.id(), r.empId(), r.start(), r.end(),
                        r.submittedAt(), route.target(), route.reason()));
            }
        }

        List<ReqRow> cancels = jdbc.sql("""
                select c.id, r.employee_id, r.start_date, r.end_date, c.created_at, lt.confidential
                from leave_cancellations c
                join leave_requests r on r.id = c.leave_request_id
                join leave_types lt on lt.id = r.leave_type_id
                where c.state = 'PENDING'
                order by c.created_at asc
                """).query((rs, i) -> new ReqRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date").toLocalDate(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getBoolean("confidential"))).list();

        for (ReqRow c : cancels) {
            if (c.conf() && !confidentialAllowed) continue;
            DecisionRoute route = decisionRouter.route(c.empId(), c.conf());
            boolean forSup = !c.conf() && supervisorEmployeeId != null
                    && route.target() == RouteTarget.SUPERVISOR
                    && supervisorEmployeeId.equals(route.supervisorEmployeeId());
            boolean forHr = hr && route.target() == RouteTarget.HR;
            if (forSup || forHr) {
                out.add(new PendingDecisionRef(DecisionType.LEAVE_CANCELLATION, c.id(), c.empId(), c.start(), c.end(),
                        c.submittedAt(), route.target(), route.reason()));
            }
        }
        return out;
    }

    @Override
    public List<AttentionItemRef> items(AttentionQuery query) {
        if (!query.permissions().contains(Permissions.REPORT_HR)
                && !query.permissions().contains(Permissions.LEAVE_READ_ALL)) {
            return List.of();
        }
        boolean canConf = query.permissions().contains(Permissions.LEAVE_CONFIDENTIAL);
        List<AttentionItemRef> out = new ArrayList<>();

        jdbc.sql("""
                select r.id, r.employee_id
                from leave_requests r
                join leave_types lt on lt.id = r.leave_type_id
                where r.state = 'PENDING'
                  and (:canConf or lt.confidential = false)
                  and (cast(:empId as uuid) is null or r.employee_id = :empId)
                """)
                .param("canConf", canConf)
                .param("empId", query.employeeId())
                .query((rs, i) -> new AttentionItemRef(
                        AttentionKind.PENDING_LEAVE,
                        rs.getObject("employee_id", UUID.class),
                        null,
                        "/leave/requests/" + rs.getObject("id", UUID.class)))
                .list().forEach(out::add);

        jdbc.sql("""
                select r.id, r.employee_id
                from leave_cancellations c
                join leave_requests r on r.id = c.leave_request_id
                join leave_types lt on lt.id = r.leave_type_id
                where c.state = 'PENDING'
                  and (:canConf or lt.confidential = false)
                  and (cast(:empId as uuid) is null or r.employee_id = :empId)
                """)
                .param("canConf", canConf)
                .param("empId", query.employeeId())
                .query((rs, i) -> new AttentionItemRef(
                        AttentionKind.PENDING_CANCELLATION,
                        rs.getObject("employee_id", UUID.class),
                        null,
                        "/leave/approvals"))
                .list().forEach(out::add);

        // Approved leave overlapping an active calendar holiday -> LEAVE_TO_REVIEW
        jdbc.sql("""
                select distinct r.id, r.employee_id
                from leave_requests r
                join leave_request_halves h on h.leave_request_id = r.id and h.active = true
                join calendar_entries ce on ce.entry_date = h.leave_date and ce.state = 'ACTIVE'
                where r.state = 'APPROVED'
                  and (cast(:empId as uuid) is null or r.employee_id = :empId)
                """)
                .param("empId", query.employeeId())
                .query((rs, i) -> new AttentionItemRef(
                        AttentionKind.LEAVE_TO_REVIEW,
                        rs.getObject("employee_id", UUID.class),
                        null,
                        "/leave/requests/" + rs.getObject("id", UUID.class)))
                .list().forEach(out::add);

        return out;
    }
}
