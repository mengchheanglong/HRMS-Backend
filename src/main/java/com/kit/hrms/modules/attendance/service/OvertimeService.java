package com.kit.hrms.modules.attendance.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.Decision;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.workflow.RouteTarget;
import com.kit.hrms.modules.attendance.api.ApprovedOvertime;
import com.kit.hrms.modules.attendance.api.OvertimeFeed;
import com.kit.hrms.modules.attendance.api.ScheduleDayRef;
import com.kit.hrms.modules.attendance.api.ScheduleKind;
import com.kit.hrms.modules.attendance.api.TimeInterval;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CreateOvertimeRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.DecideCorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.OvertimeResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.OvertimeStatus;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import com.kit.hrms.modules.notification.api.NotificationType;
import com.kit.hrms.modules.organization.api.DecisionRoute;
import com.kit.hrms.modules.organization.api.DecisionRouter;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Overtime requests (ATT-06, kept extra #4). */
@Service
public class OvertimeService implements OvertimeFeed {

    private final JdbcClient jdbc;
    private final WorkScheduleService scheduleService;
    private final EmployeeLookup employeeLookup;
    private final DecisionRouter decisionRouter;
    private final UserAccounts userAccounts;
    private final NotificationSender notificationSender;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;

    public OvertimeService(JdbcClient jdbc, WorkScheduleService scheduleService, EmployeeLookup employeeLookup,
            DecisionRouter decisionRouter, UserAccounts userAccounts, NotificationSender notificationSender,
            AccessScope accessScope, CurrentUser currentUser, AuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.scheduleService = scheduleService;
        this.employeeLookup = employeeLookup;
        this.decisionRouter = decisionRouter;
        this.userAccounts = userAccounts;
        this.notificationSender = notificationSender;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApprovedOvertime> approvedBetween(Collection<UUID> employeeIds, LocalDate from, LocalDate to) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                select id, employee_id, work_date, hours
                from overtime_requests
                where employee_id in (:empIds)
                  and status = 'APPROVED'
                  and work_date between :from and :to
                order by work_date asc
                """)
                .param("empIds", employeeIds)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> new ApprovedOvertime(
                        rs.getObject("id", UUID.class),
                        rs.getObject("employee_id", UUID.class),
                        rs.getDate("work_date").toLocalDate(),
                        rs.getBigDecimal("hours")))
                .list();
    }

    @Transactional(readOnly = true)
    public List<OvertimeResponse> listMine(OvertimeStatus status, LocalDate from, LocalDate to) {
        UUID empId = currentUser.employeeId();
        StringBuilder sql = new StringBuilder(SELECT_SQL + " where o.employee_id = :empId");
        Map<String, Object> params = new HashMap<>();
        params.put("empId", empId);
        if (status != null) {
            sql.append(" and o.status = :status");
            params.put("status", status.name());
        }
        if (from != null) {
            sql.append(" and o.work_date >= :from");
            params.put("from", from);
        }
        if (to != null) {
            sql.append(" and o.work_date <= :to");
            params.put("to", to);
        }
        sql.append(" order by o.work_date desc, o.created_at desc");
        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        return toResponses(q.query(this::mapRow).list());
    }

    @Transactional
    public OvertimeResponse create(CreateOvertimeRequest request) {
        UUID empId = currentUser.employeeId();
        LocalDate today = LocalDate.ofInstant(clock.instant(), WorkScheduleService.CAMPUS_ZONE);
        if (request.workDate().isBefore(today.minusDays(7)) || request.workDate().isAfter(today.plusDays(30))) {
            throw new AppException(AttendanceErrorCode.OVERTIME_DATE_OUT_OF_RANGE);
        }
        if (!request.startTime().isBefore(request.endTime())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Start time must be before end time.");
        }
        long minutes = Duration.between(request.startTime(), request.endTime()).toMinutes();
        BigDecimal hours = BigDecimal.valueOf(minutes)
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        if (hours.compareTo(BigDecimal.ZERO) <= 0 || hours.compareTo(new BigDecimal("12.00")) > 0) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Overtime must be more than 0 and at most 12 hours.");
        }

        ScheduleDayRef sched = scheduleService.resolve(empId, request.workDate(), request.workDate()).getFirst();
        if (sched.kind() == ScheduleKind.WORKDAY) {
            for (TimeInterval ti : sched.intervals()) {
                if (request.startTime().isBefore(ti.end()) && request.endTime().isAfter(ti.start())) {
                    throw new AppException(AttendanceErrorCode.OVERTIME_DURING_SCHEDULE);
                }
            }
        }

        boolean overlaps = jdbc.sql("""
                select exists(select 1 from overtime_requests
                where employee_id = :empId
                  and work_date = :date
                  and status in ('PENDING', 'APPROVED')
                  and start_time < :endTime
                  and end_time > :startTime)
                """)
                .param("empId", empId)
                .param("date", request.workDate())
                .param("startTime", request.startTime())
                .param("endTime", request.endTime())
                .query(Boolean.class)
                .single();
        if (overlaps) {
            throw new AppException(AttendanceErrorCode.OVERTIME_OVERLAP);
        }

        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into overtime_requests (id, employee_id, work_date, start_time, end_time, hours,
                    reason, status, created_at, updated_at, version)
                values (:id, :empId, :date, :start, :end, :hours, :reason, 'PENDING', :now, :now, 0)
                """)
                .param("id", id)
                .param("empId", empId)
                .param("date", request.workDate())
                .param("start", request.startTime())
                .param("end", request.endTime())
                .param("hours", hours)
                .param("reason", request.reason().strip())
                .param("now", Timestamp.from(now))
                .update();

        DecisionRoute route = decisionRouter.route(empId, false);
        if (route.target() == RouteTarget.SUPERVISOR && route.supervisorEmployeeId() != null) {
            userAccounts.findByEmployeeId(route.supervisorEmployeeId()).ifPresent(sup ->
                    notificationSender.send(new NotificationCommand(
                            "overtime.submitted:" + id,
                            NotificationType.OVERTIME_SUBMITTED,
                            Set.of(sup.id()),
                            "Overtime request waiting for decision",
                            "A team member submitted an overtime request for your review.",
                            "/overtime")));
        }

        return toResponses(List.of(findOrThrow(id))).getFirst();
    }

    @Transactional
    public OvertimeResponse cancel(UUID id) {
        UUID empId = currentUser.employeeId();
        OvertimeRow row = findOrThrow(id);
        if (!row.employeeId().equals(empId)) {
            throw new ResourceNotFoundException();
        }
        if (row.status() != OvertimeStatus.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a pending overtime request can be cancelled.");
        }
        jdbc.sql("update overtime_requests set status = 'CANCELLED', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
        return toResponses(List.of(findOrThrow(id))).getFirst();
    }

    @Transactional(readOnly = true)
    public PagedResponse<OvertimeResponse> list(OvertimeStatus status, UUID departmentId, UUID employeeId,
            LocalDate from, LocalDate to, Boolean assignedToMe, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.OVERTIME_DECIDE_ALL);
        if (scoped.isPresent() && scoped.get().isEmpty()) {
            return new PagedResponse<>(List.of(), new PagedResponse.PageMeta(safePage, safeSize, 0, 0));
        }

        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (scoped.isPresent()) {
            where.append(" and o.employee_id in (:scopeIds)");
            params.put("scopeIds", scoped.get());
        }
        if (status != null) {
            where.append(" and o.status = :status");
            params.put("status", status.name());
        }
        if (employeeId != null) {
            where.append(" and o.employee_id = :empId");
            params.put("empId", employeeId);
        }
        if (departmentId != null && scoped.isEmpty()) {
            where.append(" and exists(select 1 from employees e where e.id = o.employee_id and e.department_id = :deptId)");
            params.put("deptId", departmentId);
        }
        if (from != null) {
            where.append(" and o.work_date >= :from");
            params.put("from", from);
        }
        if (to != null) {
            where.append(" and o.work_date <= :to");
            params.put("to", to);
        }

        String orderBy = switch (sort == null ? "workDate,desc" : sort) {
            case "workDate,asc" -> " order by o.work_date asc, o.id asc";
            case "createdAt,asc" -> " order by o.created_at asc, o.id asc";
            case "createdAt,desc" -> " order by o.created_at desc, o.id desc";
            default -> " order by o.work_date desc, o.id desc";
        };

        var listQ = jdbc.sql(SELECT_SQL + where + orderBy);
        for (var e : params.entrySet()) listQ = listQ.param(e.getKey(), e.getValue());
        List<OvertimeResponse> all = toResponses(listQ.query(this::mapRow).list());
        if (Boolean.TRUE.equals(assignedToMe)) {
            all = all.stream().filter(r -> r.status() == OvertimeStatus.PENDING && r.canDecide()).toList();
        }
        long total = all.size();
        int fromIdx = Math.min(safePage * safeSize, all.size());
        int toIdx = Math.min(fromIdx + safeSize, all.size());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(all.subList(fromIdx, toIdx),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional
    public OvertimeResponse approve(UUID id, DecideCorrectionRequest request) {
        OvertimeRow row = lockOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        String takeover = request == null ? null : request.takeoverReason();
        decisionRouter.requireDecisionMaker(row.employeeId(), false, takeover);
        if (row.status() != OvertimeStatus.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This overtime request has already been decided.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update overtime_requests
                set status = 'APPROVED', decided_by = :actor, decided_at = :now,
                    decision_reason = :reason, takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reason", request == null || request.reason() == null ? null : request.reason().strip())
                .param("takeover", takeover == null ? null : takeover.strip())
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("overtime.approve", "OvertimeRequest", id, row.employeeId(),
                new FieldChange("status", "PENDING", "APPROVED")));

        notifyDecided(row.employeeId(), id);
        return toResponses(List.of(findOrThrow(id))).getFirst();
    }

    @Transactional
    public OvertimeResponse reject(UUID id, DecideCorrectionRequest request) {
        OvertimeRow row = lockOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "A reason is required to reject overtime.");
        }
        decisionRouter.requireDecisionMaker(row.employeeId(), false, request.takeoverReason());
        if (row.status() != OvertimeStatus.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This overtime request has already been decided.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update overtime_requests
                set status = 'REJECTED', decided_by = :actor, decided_at = :now,
                    decision_reason = :reason, takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reason", request.reason().strip())
                .param("takeover", request.takeoverReason() == null ? null : request.takeoverReason().strip())
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("overtime.reject", "OvertimeRequest", id, row.employeeId(),
                new FieldChange("status", "PENDING", "REJECTED")));

        notifyDecided(row.employeeId(), id);
        return toResponses(List.of(findOrThrow(id))).getFirst();
    }

    private void notifyDecided(UUID employeeId, UUID otId) {
        userAccounts.findByEmployeeId(employeeId).ifPresent(user ->
                notificationSender.send(new NotificationCommand(
                        "overtime.decided:" + otId,
                        NotificationType.OVERTIME_DECIDED,
                        Set.of(user.id()),
                        "Overtime request decided",
                        "Your overtime request was decided.",
                        "/me/overtime")));
    }

    private OvertimeRow findOrThrow(UUID id) {
        return jdbc.sql(SELECT_SQL + " where o.id = :id").param("id", id)
                .query(this::mapRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private OvertimeRow lockOrThrow(UUID id) {
        return jdbc.sql(SELECT_SQL + " where o.id = :id for update").param("id", id)
                .query(this::mapRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private List<OvertimeResponse> toResponses(List<OvertimeRow> rows) {
        if (rows.isEmpty()) return List.of();
        Set<UUID> empIds = rows.stream().map(OvertimeRow::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(empIds);
        UUID callerEmpId = currentUser.get().employeeId();
        boolean callerIsHr = currentUser.has(Permissions.OVERTIME_DECIDE_ALL);

        List<OvertimeResponse> out = new ArrayList<>(rows.size());
        for (OvertimeRow r : rows) {
            EmployeeRef emp = employees.get(r.employeeId());
            EmployeeSummary summary = emp == null
                    ? new EmployeeSummary(r.employeeId(), "", "", null, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), null, emp.positionTitle());
            DecisionRoute route = decisionRouter.route(r.employeeId(), false);
            boolean notSelf = !currentUser.isSelf(r.employeeId());
            boolean canDecide = r.status() == OvertimeStatus.PENDING && notSelf && (
                    (route.target() == RouteTarget.SUPERVISOR && callerEmpId != null
                            && callerEmpId.equals(route.supervisorEmployeeId()))
                    || callerIsHr);
            Ref approver = route.supervisorEmployeeId() == null ? null
                    : new Ref(route.supervisorEmployeeId(), "Supervisor");
            Decision decision = r.decidedBy() == null ? null
                    : new Decision(new Ref(r.decidedBy(), "Reviewer"), r.decidedAt(), r.decisionReason());
            out.add(new OvertimeResponse(r.id(), summary, r.workDate(), r.startTime(), r.endTime(),
                    r.hours(), r.reason(), r.status(), approver, decision, canDecide));
        }
        return out;
    }

    private static final String SELECT_SQL = """
            select o.id, o.employee_id, o.work_date, o.start_time, o.end_time, o.hours, o.reason,
                   o.status, o.decided_by, o.decided_at, o.decision_reason
            from overtime_requests o
            """;

    private OvertimeRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new OvertimeRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getDate("work_date").toLocalDate(),
                rs.getTime("start_time").toLocalTime(),
                rs.getTime("end_time").toLocalTime(),
                rs.getBigDecimal("hours"),
                rs.getString("reason"),
                OvertimeStatus.valueOf(rs.getString("status")),
                rs.getObject("decided_by", UUID.class),
                rs.getTimestamp("decided_at") == null ? null : rs.getTimestamp("decided_at").toInstant(),
                rs.getString("decision_reason"));
    }

    private record OvertimeRow(UUID id, UUID employeeId, LocalDate workDate, LocalTime startTime, LocalTime endTime,
            BigDecimal hours, String reason, OvertimeStatus status, UUID decidedBy, Instant decidedAt,
            String decisionReason) {}
}
