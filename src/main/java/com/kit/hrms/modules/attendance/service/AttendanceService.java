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
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.attendance.api.AttendanceDayRef;
import com.kit.hrms.modules.attendance.api.AttendanceDays;
import com.kit.hrms.modules.attendance.api.DayFlag;
import com.kit.hrms.modules.attendance.api.DayStatus;
import com.kit.hrms.modules.attendance.api.ScheduleKind;
import com.kit.hrms.modules.attendance.api.TimeInterval;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.AttendanceDayResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.AttendanceEventDto;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionKind;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionState;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.DecideCorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.DirectCorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleDayResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.TodayResponse;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeFilter;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.leave.api.ApprovedLeave;
import com.kit.hrms.modules.leave.api.LeaveHalfRef;
import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import com.kit.hrms.modules.notification.api.NotificationType;
import com.kit.hrms.modules.organization.api.DecisionRoute;
import com.kit.hrms.modules.organization.api.DecisionRouter;
import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttendanceService implements AttendanceDays {

    private final JdbcClient jdbc;
    private final WorkScheduleService scheduleService;
    private final ObjectProvider<ApprovedLeave> approvedLeaveProvider;
    private final EmployeeLookup employeeLookup;
    private final ReportingLines reportingLines;
    private final DecisionRouter decisionRouter;
    private final UserAccounts userAccounts;
    private final AppSettings appSettings;
    private final NotificationSender notificationSender;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;

    public AttendanceService(JdbcClient jdbc, WorkScheduleService scheduleService,
            ObjectProvider<ApprovedLeave> approvedLeaveProvider, EmployeeLookup employeeLookup,
            ReportingLines reportingLines, DecisionRouter decisionRouter, UserAccounts userAccounts,
            AppSettings appSettings, NotificationSender notificationSender, AccessScope accessScope,
            CurrentUser currentUser, AuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.scheduleService = scheduleService;
        this.approvedLeaveProvider = approvedLeaveProvider;
        this.employeeLookup = employeeLookup;
        this.reportingLines = reportingLines;
        this.decisionRouter = decisionRouter;
        this.userAccounts = userAccounts;
        this.appSettings = appSettings;
        this.notificationSender = notificationSender;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    // ---- AttendanceDays SPI ----

    @Override
    @Transactional(readOnly = true)
    public List<AttendanceDayRef> days(Collection<UUID> employeeIds, LocalDate from, LocalDate to) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return List.of();
        }
        return computeDays(employeeIds, from, to, false).stream()
                .map(d -> new AttendanceDayRef(d.employee().id(), d.workDate(), d.status(), d.flags(),
                        d.effectiveIn(), d.effectiveOut(), d.workMinutes()))
                .toList();
    }

    // ---- Self-service attendance ----

    @Transactional(readOnly = true)
    public TodayResponse today() {
        UUID empId = currentUser.employeeId();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, WorkScheduleService.CAMPUS_ZONE);
        AttendanceDayResponse day = computeDays(List.of(empId), today, today, false).getFirst();
        boolean hasIn = hasEvent(empId, today, "IN");
        boolean hasOut = hasEvent(empId, today, "OUT");
        return new TodayResponse(day, !hasIn, hasIn && !hasOut, now);
    }

    @Transactional
    public TodayResponse checkIn() {
        UUID empId = currentUser.employeeId();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, WorkScheduleService.CAMPUS_ZONE);
        int grace = appSettings.getInt("attendance.late-grace-minutes");

        int inserted = jdbc.sql("""
                insert into attendance_events (id, employee_id, work_date, type, occurred_at, created_at)
                values (:id, :empId, :date, 'IN', :now, :now)
                on conflict (employee_id, work_date, type) do nothing
                """)
                .param("id", UUID.randomUUID())
                .param("empId", empId)
                .param("date", today)
                .param("now", Timestamp.from(now))
                .update();

        if (inserted > 0) {
            jdbc.sql("""
                    insert into attendance_days (id, employee_id, work_date, effective_in, late_grace_minutes,
                        source, created_at, updated_at, version)
                    values (:id, :empId, :date, :now, :grace, 'EVENTS', :now, :now, 0)
                    on conflict (employee_id, work_date) do update
                    set effective_in = coalesce(attendance_days.effective_in, excluded.effective_in),
                        updated_at = excluded.updated_at,
                        version = attendance_days.version + 1
                    """)
                    .param("id", UUID.randomUUID())
                    .param("empId", empId)
                    .param("date", today)
                    .param("now", Timestamp.from(now))
                    .param("grace", grace)
                    .update();
        }
        return today();
    }

    @Transactional
    public TodayResponse checkOut() {
        UUID empId = currentUser.employeeId();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, WorkScheduleService.CAMPUS_ZONE);

        if (!hasEvent(empId, today, "IN")) {
            throw new AppException(AttendanceErrorCode.NOT_CHECKED_IN,
                    "No open check-in found for today. If you forgot to check out yesterday, request a correction.");
        }

        int inserted = jdbc.sql("""
                insert into attendance_events (id, employee_id, work_date, type, occurred_at, created_at)
                values (:id, :empId, :date, 'OUT', :now, :now)
                on conflict (employee_id, work_date, type) do nothing
                """)
                .param("id", UUID.randomUUID())
                .param("empId", empId)
                .param("date", today)
                .param("now", Timestamp.from(now))
                .update();

        if (inserted > 0) {
            jdbc.sql("""
                    update attendance_days
                    set effective_out = :now, updated_at = :now, version = version + 1
                    where employee_id = :empId and work_date = :date and source = 'EVENTS'
                    """)
                    .param("now", Timestamp.from(now))
                    .param("empId", empId)
                    .param("date", today)
                    .update();
        }
        return today();
    }

    @Transactional(readOnly = true)
    public List<AttendanceDayResponse> myDays(LocalDate from, LocalDate to) {
        WorkScheduleService.validateRange(from, to);
        return computeDays(List.of(currentUser.employeeId()), from, to, false);
    }

    // ---- Team / HR attendance ----

    @Transactional(readOnly = true)
    public PagedResponse<AttendanceDayResponse> listDays(LocalDate from, LocalDate to, UUID employeeId,
            UUID departmentId, DayStatus status, int page, int size, String sort) {
        WorkScheduleService.validateRange(from, to);
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        boolean isHr = currentUser.has(Permissions.ATTENDANCE_READ_ALL);

        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.ATTENDANCE_READ_ALL);
        List<UUID> targetEmpIds;
        if (employeeId != null) {
            accessScope.requireEmployee(employeeId, Permissions.ATTENDANCE_READ_ALL, Permissions.ATTENDANCE_READ_TEAM);
            targetEmpIds = List.of(employeeId);
        } else if (scoped.isPresent()) {
            targetEmpIds = new ArrayList<>(scoped.get());
        } else {
            List<EmployeeRef> emps = employeeLookup.findRegistered(
                    new EmployeeFilter(departmentId, EmployeeStatus.ACTIVE));
            targetEmpIds = emps.stream().map(EmployeeRef::id).toList();
        }

        if (targetEmpIds.isEmpty()) {
            return new PagedResponse<>(List.of(), new PagedResponse.PageMeta(safePage, safeSize, 0, 0));
        }

        // Supervisors see at most 92 days back from today
        if (!isHr) {
            LocalDate minAllowed = LocalDate.now(clock).minusDays(92);
            if (from.isBefore(minAllowed)) {
                from = minAllowed;
                if (to.isBefore(from)) {
                    return new PagedResponse<>(List.of(), new PagedResponse.PageMeta(safePage, safeSize, 0, 0));
                }
            }
        }

        List<AttendanceDayResponse> all = computeDays(targetEmpIds, from, to, isHr);
        if (status != null) {
            all = all.stream().filter(d -> d.status() == status).toList();
        }

        Comparator<AttendanceDayResponse> cmp = switch (sort == null ? "workDate,desc" : sort) {
            case "workDate,asc" -> Comparator.comparing(AttendanceDayResponse::workDate)
                    .thenComparing(d -> d.employee().fullName());
            case "employeeName,asc" -> Comparator.comparing((AttendanceDayResponse d) -> d.employee().fullName())
                    .thenComparing(AttendanceDayResponse::workDate, Comparator.reverseOrder());
            case "employeeName,desc" -> Comparator.comparing((AttendanceDayResponse d) -> d.employee().fullName(),
                    Comparator.reverseOrder())
                    .thenComparing(AttendanceDayResponse::workDate, Comparator.reverseOrder());
            default -> Comparator.comparing(AttendanceDayResponse::workDate, Comparator.reverseOrder())
                    .thenComparing(d -> d.employee().fullName());
        };
        List<AttendanceDayResponse> sorted = all.stream().sorted(cmp).toList();

        long total = sorted.size();
        int fromIdx = Math.min(safePage * safeSize, sorted.size());
        int toIdx = Math.min(fromIdx + safeSize, sorted.size());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(sorted.subList(fromIdx, toIdx),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public AttendanceDayResponse getDayDetail(UUID employeeId, LocalDate date) {
        accessScope.requireEmployee(employeeId, Permissions.ATTENDANCE_READ_ALL, Permissions.ATTENDANCE_READ_TEAM);
        boolean isHr = currentUser.has(Permissions.ATTENDANCE_READ_ALL);
        AttendanceDayResponse base = computeDays(List.of(employeeId), date, date, isHr).getFirst();

        List<AttendanceEventDto> events = jdbc.sql("""
                select id, type, occurred_at
                from attendance_events
                where employee_id = :empId and work_date = :date
                order by occurred_at asc
                """)
                .param("empId", employeeId)
                .param("date", date)
                .query((rs, i) -> new AttendanceEventDto(
                        rs.getObject("id", UUID.class),
                        rs.getString("type"),
                        rs.getTimestamp("occurred_at").toInstant()))
                .list();

        List<CorrectionRow> corrRows = jdbc.sql(CORRECTION_SELECT
                + " where c.employee_id = :empId and c.work_date = :date order by c.submitted_at desc")
                .param("empId", employeeId)
                .param("date", date)
                .query(this::mapCorrection)
                .list();

        List<CorrectionResponse> corrections = toCorrectionResponses(corrRows);
        return new AttendanceDayResponse(base.employee(), base.workDate(), base.schedule(),
                base.effectiveIn(), base.effectiveOut(), base.elapsedMinutes(), base.deductedMinutes(),
                base.workMinutes(), base.status(), base.flags(), base.pendingCorrection(), events, corrections);
    }

    // ---- Corrections ----

    @Transactional(readOnly = true)
    public List<CorrectionResponse> myCorrections(CorrectionState state) {
        UUID empId = currentUser.employeeId();
        String sql = CORRECTION_SELECT + " where c.employee_id = :empId"
                + (state != null ? " and c.state = :state" : "")
                + " order by c.submitted_at desc";
        var q = jdbc.sql(sql).param("empId", empId);
        if (state != null) {
            q = q.param("state", state.name());
        }
        return toCorrectionResponses(q.query(this::mapCorrection).list());
    }

    @Transactional
    public CorrectionResponse requestCorrection(CorrectionRequest request) {
        UUID empId = currentUser.employeeId();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, WorkScheduleService.CAMPUS_ZONE);
        int windowDays = appSettings.getInt("attendance.correction-window-days");

        if (request.workDate().isAfter(today) || request.workDate().isBefore(today.minusDays(windowDays))) {
            throw new AppException(AttendanceErrorCode.CORRECTION_WINDOW_CLOSED);
        }
        if (request.checkOut() != null && !request.checkIn().isBefore(request.checkOut())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Check-in must be before check-out.");
        }

        Instant newIn = request.workDate().atTime(request.checkIn()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant();
        Instant newOut = request.checkOut() == null ? null
                : request.workDate().atTime(request.checkOut()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant();
        if (newIn.isAfter(now) || (newOut != null && newOut.isAfter(now))) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Correction times cannot be in the future.");
        }

        DayRow existingDay = findDayRow(empId, request.workDate());
        UUID id = UUID.randomUUID();
        try {
            jdbc.sql("""
                    insert into attendance_corrections (id, employee_id, work_date, kind, old_in, old_out,
                        new_in, new_out, no_attendance, reason, state, submitted_at, updated_at, version)
                    values (:id, :empId, :date, 'REQUEST', :oldIn, :oldOut, :newIn, :newOut, false,
                        :reason, 'PENDING', :now, :now, 0)
                    """)
                    .param("id", id)
                    .param("empId", empId)
                    .param("date", request.workDate())
                    .param("oldIn", existingDay == null || existingDay.effectiveIn() == null ? null
                            : Timestamp.from(existingDay.effectiveIn()))
                    .param("oldOut", existingDay == null || existingDay.effectiveOut() == null ? null
                            : Timestamp.from(existingDay.effectiveOut()))
                    .param("newIn", Timestamp.from(newIn))
                    .param("newOut", newOut == null ? null : Timestamp.from(newOut))
                    .param("reason", request.reason().strip())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(AttendanceErrorCode.CORRECTION_PENDING);
        }

        audit.record(AuditEntry.business("attendance.correction.submit", "AttendanceCorrection", id, empId,
                new FieldChange("workDate", null, request.workDate().toString())));

        DecisionRoute route = decisionRouter.route(empId, false);
        if (route.target() == RouteTarget.SUPERVISOR && route.supervisorEmployeeId() != null) {
            userAccounts.findByEmployeeId(route.supervisorEmployeeId()).ifPresent(supUser ->
                    notificationSender.send(new NotificationCommand(
                            "correction.submitted:" + id,
                            NotificationType.CORRECTION_SUBMITTED,
                            Set.of(supUser.id()),
                            "Attendance correction waiting for decision",
                            "A team member submitted an attendance correction for your review.",
                            "/attendance/corrections")));
        }

        return getCorrection(id);
    }

    @Transactional
    public CorrectionResponse withdrawCorrection(UUID id) {
        UUID empId = currentUser.employeeId();
        CorrectionRow row = findCorrectionOrThrow(id);
        if (!row.employeeId().equals(empId)) {
            throw new ResourceNotFoundException();
        }
        if (row.state() != CorrectionState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a pending correction can be withdrawn.");
        }
        jdbc.sql("update attendance_corrections set state = 'WITHDRAWN', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
        audit.record(AuditEntry.business("attendance.correction.withdraw", "AttendanceCorrection", id, empId,
                new FieldChange("state", "PENDING", "WITHDRAWN")));
        return getCorrection(id);
    }

    @Transactional(readOnly = true)
    public List<CorrectionResponse> listCorrections(CorrectionState state, UUID employeeId, Boolean assignedToMe) {
        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.ATTENDANCE_CORRECT);
        if (scoped.isPresent() && scoped.get().isEmpty()) {
            return List.of();
        }
        StringBuilder sql = new StringBuilder(CORRECTION_SELECT + " where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (scoped.isPresent()) {
            sql.append(" and c.employee_id in (:scopeIds)");
            params.put("scopeIds", scoped.get());
        }
        if (state != null) {
            sql.append(" and c.state = :state");
            params.put("state", state.name());
        }
        if (employeeId != null) {
            sql.append(" and c.employee_id = :empId");
            params.put("empId", employeeId);
        }
        sql.append(" order by c.submitted_at desc");
        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) {
            q = q.param(e.getKey(), e.getValue());
        }
        List<CorrectionResponse> list = toCorrectionResponses(q.query(this::mapCorrection).list());
        if (Boolean.TRUE.equals(assignedToMe)) {
            list = list.stream().filter(c -> c.state() == CorrectionState.PENDING && c.canDecide()).toList();
        }
        return list;
    }

    @Transactional(readOnly = true)
    public CorrectionResponse getCorrection(UUID id) {
        CorrectionRow row = findCorrectionOrThrow(id);
        if (!currentUser.isSelf(row.employeeId())) {
            accessScope.requireEmployee(row.employeeId(), Permissions.ATTENDANCE_CORRECT,
                    Permissions.ATTENDANCE_READ_TEAM);
        }
        return toCorrectionResponses(List.of(row)).getFirst();
    }

    @Transactional
    public CorrectionResponse approveCorrection(UUID id, DecideCorrectionRequest request) {
        CorrectionRow row = lockCorrectionOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        String takeover = request == null ? null : request.takeoverReason();
        try {
            decisionRouter.requireDecisionMaker(row.employeeId(), false, takeover);
        } catch (AppException ex) {
            if (ex.code() == CommonErrorCode.ACCESS_DENIED) {
                throw new AppException(AttendanceErrorCode.NOT_DECISION_MAKER);
            }
            throw ex;
        }
        if (row.state() == CorrectionState.APPROVED && currentUser.userId().equals(row.decidedBy())) {
            return getCorrection(id);
        }
        if (row.state() != CorrectionState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This correction has already been decided.");
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update attendance_corrections
                set state = 'APPROVED', decided_by = :actor, decided_at = :now,
                    decision_reason = :reason, takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reason", request == null || request.reason() == null ? null : request.reason().strip())
                .param("takeover", takeover == null ? null : takeover.strip())
                .param("id", id)
                .update();

        applyCorrectionToDay(row.employeeId(), row.workDate(), row.newIn(), row.newOut(), row.noAttendance(), now);

        audit.record(AuditEntry.business("attendance.correction.approve", "AttendanceCorrection", id, row.employeeId(),
                new FieldChange("state", "PENDING", "APPROVED")));

        notifyRequesterDecided(row.employeeId(), id);
        return getCorrection(id);
    }

    @Transactional
    public CorrectionResponse rejectCorrection(UUID id, DecideCorrectionRequest request) {
        CorrectionRow row = lockCorrectionOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "A reason is required to reject a correction.");
        }
        try {
            decisionRouter.requireDecisionMaker(row.employeeId(), false, request.takeoverReason());
        } catch (AppException ex) {
            if (ex.code() == CommonErrorCode.ACCESS_DENIED) {
                throw new AppException(AttendanceErrorCode.NOT_DECISION_MAKER);
            }
            throw ex;
        }
        if (row.state() == CorrectionState.REJECTED && currentUser.userId().equals(row.decidedBy())) {
            return getCorrection(id);
        }
        if (row.state() != CorrectionState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This correction has already been decided.");
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update attendance_corrections
                set state = 'REJECTED', decided_by = :actor, decided_at = :now,
                    decision_reason = :reason, takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reason", request.reason().strip())
                .param("takeover", request.takeoverReason() == null ? null : request.takeoverReason().strip())
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("attendance.correction.reject", "AttendanceCorrection", id, row.employeeId(),
                new FieldChange("state", "PENDING", "REJECTED")));

        notifyRequesterDecided(row.employeeId(), id);
        return getCorrection(id);
    }

    @Transactional
    public CorrectionResponse directCorrection(DirectCorrectionRequest request) {
        employeeLookup.get(request.employeeId());
        accessScope.requireNotSelf(request.employeeId());
        Instant newIn = null;
        Instant newOut = null;
        if (!request.noAttendance()) {
            if (request.checkIn() == null) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                        "Check-in time is required unless marking no attendance.");
            }
            if (request.checkOut() != null && !request.checkIn().isBefore(request.checkOut())) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Check-in must be before check-out.");
            }
            newIn = request.workDate().atTime(request.checkIn()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant();
            newOut = request.checkOut() == null ? null
                    : request.workDate().atTime(request.checkOut()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant();
        }

        DayRow existingDay = findDayRow(request.employeeId(), request.workDate());
        Instant now = clock.instant();
        UUID id = UUID.randomUUID();

        jdbc.sql("""
                insert into attendance_corrections (id, employee_id, work_date, kind, old_in, old_out,
                    new_in, new_out, no_attendance, reason, state, decided_by, decided_at, decision_reason,
                    submitted_at, updated_at, version)
                values (:id, :empId, :date, 'DIRECT', :oldIn, :oldOut, :newIn, :newOut, :noAtt,
                    :reason, 'APPROVED', :actor, :now, :reason, :now, :now, 0)
                """)
                .param("id", id)
                .param("empId", request.employeeId())
                .param("date", request.workDate())
                .param("oldIn", existingDay == null || existingDay.effectiveIn() == null ? null
                        : Timestamp.from(existingDay.effectiveIn()))
                .param("oldOut", existingDay == null || existingDay.effectiveOut() == null ? null
                        : Timestamp.from(existingDay.effectiveOut()))
                .param("newIn", newIn == null ? null : Timestamp.from(newIn))
                .param("newOut", newOut == null ? null : Timestamp.from(newOut))
                .param("noAtt", request.noAttendance())
                .param("reason", request.reason().strip())
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .update();

        applyCorrectionToDay(request.employeeId(), request.workDate(), newIn, newOut, request.noAttendance(), now);

        audit.record(AuditEntry.business("attendance.correction.direct", "AttendanceCorrection", id,
                request.employeeId(), new FieldChange("workDate", null, request.workDate().toString())));

        return getCorrection(id);
    }

    // ---- Core Day Calculator ----

    private List<AttendanceDayResponse> computeDays(Collection<UUID> employeeIds, LocalDate from, LocalDate to,
            boolean includeExceptionReason) {
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(employeeIds);
        Map<UUID, String> deptNames = loadDepartmentNames(employees.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));

        Map<EmpDateKey, DayRow> dayRows = new HashMap<>();
        jdbc.sql("""
                select employee_id, work_date, effective_in, effective_out, late_grace_minutes, source
                from attendance_days
                where employee_id in (:empIds) and work_date between :from and :to
                """)
                .param("empIds", employeeIds)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> {
                    UUID eid = rs.getObject("employee_id", UUID.class);
                    LocalDate wd = rs.getDate("work_date").toLocalDate();
                    dayRows.put(new EmpDateKey(eid, wd), new DayRow(
                            eid, wd,
                            rs.getTimestamp("effective_in") == null ? null : rs.getTimestamp("effective_in").toInstant(),
                            rs.getTimestamp("effective_out") == null ? null : rs.getTimestamp("effective_out").toInstant(),
                            rs.getInt("late_grace_minutes"),
                            rs.getString("source")));
                    return null;
                }).list();

        Set<EmpDateKey> pendingCorrections = new HashSet<>();
        jdbc.sql("""
                select employee_id, work_date
                from attendance_corrections
                where employee_id in (:empIds) and work_date between :from and :to and state = 'PENDING'
                """)
                .param("empIds", employeeIds)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> {
                    pendingCorrections.add(new EmpDateKey(
                            rs.getObject("employee_id", UUID.class),
                            rs.getDate("work_date").toLocalDate()));
                    return null;
                }).list();

        Map<EmpDateKey, LeaveHalfRef> leaves = new HashMap<>();
        ApprovedLeave approvedLeave = approvedLeaveProvider.getIfAvailable();
        if (approvedLeave != null) {
            for (LeaveHalfRef ref : approvedLeave.approved(employeeIds, from, to)) {
                leaves.put(new EmpDateKey(ref.employeeId(), ref.date()), ref);
            }
        }

        LocalDate today = LocalDate.ofInstant(clock.instant(), WorkScheduleService.CAMPUS_ZONE);
        List<AttendanceDayResponse> results = new ArrayList<>();

        for (UUID empId : employeeIds) {
            EmployeeRef emp = employees.get(empId);
            EmployeeSummary summary = emp == null
                    ? new EmployeeSummary(empId, "", "", null, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(),
                            emp.departmentId() == null ? null : deptNames.get(emp.departmentId()),
                            emp.positionTitle());
            List<ScheduleDayResponse> scheduleDays = scheduleService.resolveDetailed(empId, from, to,
                    includeExceptionReason);

            for (ScheduleDayResponse sched : scheduleDays) {
                LocalDate date = sched.date();
                EmpDateKey key = new EmpDateKey(empId, date);
                DayRow row = dayRows.get(key);
                LeaveHalfRef leave = leaves.get(key);

                Instant effIn = row == null ? null : row.effectiveIn();
                Instant effOut = row == null ? null : row.effectiveOut();
                boolean hasAttendance = effIn != null || effOut != null;

                boolean fullLeave = isFullLeave(sched, leave);
                boolean partialLeave = isPartialLeave(sched, leave);

                DayStatus status;
                if (effIn != null && effOut == null && date.equals(today)) {
                    status = DayStatus.OPEN;
                } else if (effIn != null && effOut != null) {
                    status = DayStatus.COMPLETE;
                } else if (effIn != null && effOut == null && date.isBefore(today)) {
                    status = DayStatus.MISSING_CHECK_OUT;
                } else if (!hasAttendance && sched.kind() == ScheduleKind.WORKDAY && fullLeave) {
                    status = DayStatus.ON_LEAVE;
                } else if (!hasAttendance && sched.kind() != ScheduleKind.WORKDAY) {
                    status = DayStatus.NON_WORKING;
                } else if (!hasAttendance && date.isBefore(today)) {
                    status = DayStatus.NO_RECORD;
                } else if (!hasAttendance && date.equals(today)) {
                    status = DayStatus.AWAITING_CHECK_IN;
                } else {
                    status = DayStatus.SCHEDULED;
                }

                Set<DayFlag> flags = EnumSet.noneOf(DayFlag.class);
                if (row != null && "CORRECTION".equals(row.source())) {
                    flags.add(DayFlag.CORRECTED);
                }
                if (hasAttendance && sched.kind() != ScheduleKind.WORKDAY) {
                    flags.add(DayFlag.UNSCHEDULED);
                }
                if (hasAttendance && fullLeave) {
                    flags.add(DayFlag.LEAVE_OVERLAP);
                }
                if (partialLeave) {
                    flags.add(DayFlag.PARTIAL_LEAVE);
                }
                if (effIn != null && sched.kind() == ScheduleKind.WORKDAY && !fullLeave) {
                    LocalTime expectedStart = firstUncoveredStart(sched.intervals(), leave);
                    if (expectedStart != null) {
                        int grace = row == null ? appSettings.getInt("attendance.late-grace-minutes")
                                : row.lateGraceMinutes();
                        Instant threshold = date.atTime(expectedStart).atZone(WorkScheduleService.CAMPUS_ZONE)
                                .toInstant().plusSeconds(grace * 60L);
                        if (effIn.truncatedTo(ChronoUnit.MINUTES).isAfter(threshold)) {
                            flags.add(DayFlag.LATE);
                        }
                    }
                }

                Integer elapsed = null;
                Integer deducted = null;
                Integer workMinutes = null;
                if (effIn != null && effOut != null) {
                    Instant inMin = effIn.truncatedTo(ChronoUnit.MINUTES);
                    Instant outMin = effOut.truncatedTo(ChronoUnit.MINUTES);
                    elapsed = Math.max(0, (int) Duration.between(inMin, outMin).toMinutes());
                    deducted = computeGapDeduction(date, inMin, outMin, sched.intervals());
                    workMinutes = Math.max(0, elapsed - deducted);
                }

                results.add(new AttendanceDayResponse(summary, date, sched, effIn, effOut,
                        elapsed, deducted, workMinutes, status, flags,
                        pendingCorrections.contains(key), null, null));
            }
        }
        return results;
    }

    private static boolean isFullLeave(ScheduleDayResponse sched, LeaveHalfRef leave) {
        if (leave == null || sched.kind() != ScheduleKind.WORKDAY || sched.intervals().isEmpty()) {
            return false;
        }
        if (sched.intervals().size() == 1) {
            return leave.firstHalf() || leave.secondHalf();
        }
        return leave.firstHalf() && leave.secondHalf();
    }

    private static boolean isPartialLeave(ScheduleDayResponse sched, LeaveHalfRef leave) {
        if (leave == null || sched.kind() != ScheduleKind.WORKDAY || sched.intervals().size() != 2) {
            return false;
        }
        return leave.firstHalf() ^ leave.secondHalf();
    }

    private static LocalTime firstUncoveredStart(List<TimeInterval> intervals, LeaveHalfRef leave) {
        if (intervals.isEmpty()) {
            return null;
        }
        if (intervals.size() == 2 && leave != null && leave.firstHalf() && !leave.secondHalf()) {
            return intervals.get(1).start();
        }
        return intervals.get(0).start();
    }

    private static int computeGapDeduction(LocalDate date, Instant inMin, Instant outMin,
            List<TimeInterval> intervals) {
        if (intervals.size() != 2) {
            return 0;
        }
        Instant gapStart = date.atTime(intervals.get(0).end()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant();
        Instant gapEnd = date.atTime(intervals.get(1).start()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant();
        Instant overlapStart = inMin.isAfter(gapStart) ? inMin : gapStart;
        Instant overlapEnd = outMin.isBefore(gapEnd) ? outMin : gapEnd;
        if (!overlapEnd.isAfter(overlapStart)) {
            return 0;
        }
        return (int) Duration.between(overlapStart, overlapEnd).toMinutes();
    }

    private void applyCorrectionToDay(UUID employeeId, LocalDate workDate, Instant newIn, Instant newOut,
            boolean noAttendance, Instant now) {
        int grace = appSettings.getInt("attendance.late-grace-minutes");
        jdbc.sql("""
                insert into attendance_days (id, employee_id, work_date, effective_in, effective_out,
                    late_grace_minutes, source, created_at, updated_at, version)
                values (:id, :empId, :date, :effIn, :effOut, :grace, 'CORRECTION', :now, :now, 0)
                on conflict (employee_id, work_date) do update
                set effective_in = excluded.effective_in,
                    effective_out = excluded.effective_out,
                    source = 'CORRECTION',
                    updated_at = excluded.updated_at,
                    version = attendance_days.version + 1
                """)
                .param("id", UUID.randomUUID())
                .param("empId", employeeId)
                .param("date", workDate)
                .param("effIn", noAttendance || newIn == null ? null : Timestamp.from(newIn))
                .param("effOut", noAttendance || newOut == null ? null : Timestamp.from(newOut))
                .param("grace", grace)
                .param("now", Timestamp.from(now))
                .update();
    }

    private void notifyRequesterDecided(UUID employeeId, UUID correctionId) {
        userAccounts.findByEmployeeId(employeeId).ifPresent(user ->
                notificationSender.send(new NotificationCommand(
                        "correction.decided:" + correctionId,
                        NotificationType.CORRECTION_DECIDED,
                        Set.of(user.id()),
                        "Attendance correction decided",
                        "Your attendance correction request was decided.",
                        "/me/attendance")));
    }

    private boolean hasEvent(UUID employeeId, LocalDate date, String type) {
        return jdbc.sql("""
                select exists(select 1 from attendance_events
                where employee_id = :empId and work_date = :date and type = :type)
                """)
                .param("empId", employeeId)
                .param("date", date)
                .param("type", type)
                .query(Boolean.class)
                .single();
    }

    private DayRow findDayRow(UUID employeeId, LocalDate date) {
        return jdbc.sql("""
                select employee_id, work_date, effective_in, effective_out, late_grace_minutes, source
                from attendance_days
                where employee_id = :empId and work_date = :date
                """)
                .param("empId", employeeId)
                .param("date", date)
                .query((rs, i) -> new DayRow(
                        rs.getObject("employee_id", UUID.class),
                        rs.getDate("work_date").toLocalDate(),
                        rs.getTimestamp("effective_in") == null ? null : rs.getTimestamp("effective_in").toInstant(),
                        rs.getTimestamp("effective_out") == null ? null : rs.getTimestamp("effective_out").toInstant(),
                        rs.getInt("late_grace_minutes"),
                        rs.getString("source")))
                .optional()
                .orElse(null);
    }

    private CorrectionRow findCorrectionOrThrow(UUID id) {
        return jdbc.sql(CORRECTION_SELECT + " where c.id = :id")
                .param("id", id)
                .query(this::mapCorrection)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private CorrectionRow lockCorrectionOrThrow(UUID id) {
        return jdbc.sql(CORRECTION_SELECT + " where c.id = :id for update")
                .param("id", id)
                .query(this::mapCorrection)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private List<CorrectionResponse> toCorrectionResponses(List<CorrectionRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> empIds = rows.stream().map(CorrectionRow::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = loadDepartmentNames(employees.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<UUID, String> userNames = loadUserNames(rows.stream()
                .map(CorrectionRow::decidedBy).filter(Objects::nonNull).collect(Collectors.toSet()));

        UUID callerEmpId = currentUser.get().employeeId();
        boolean callerIsHr = currentUser.has(Permissions.ATTENDANCE_CORRECT);

        List<CorrectionResponse> out = new ArrayList<>(rows.size());
        for (CorrectionRow r : rows) {
            EmployeeRef emp = employees.get(r.employeeId());
            EmployeeSummary summary = emp == null
                    ? new EmployeeSummary(r.employeeId(), "", "", null, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(),
                            emp.departmentId() == null ? null : deptNames.get(emp.departmentId()),
                            emp.positionTitle());
            DecisionRoute route = decisionRouter.route(r.employeeId(), false);
            boolean notSelf = !currentUser.isSelf(r.employeeId());
            boolean canDecide = r.state() == CorrectionState.PENDING && notSelf && (
                    (route.target() == RouteTarget.SUPERVISOR && callerEmpId != null
                            && callerEmpId.equals(route.supervisorEmployeeId()))
                    || callerIsHr);
            Decision decision = r.decidedBy() == null ? null
                    : new Decision(new Ref(r.decidedBy(), userNames.getOrDefault(r.decidedBy(), "User")),
                            r.decidedAt(), r.decisionReason());
            out.add(new CorrectionResponse(r.id(), summary, r.workDate(), r.kind(), r.oldIn(), r.oldOut(),
                    r.newIn(), r.newOut(), r.noAttendance(), r.reason(), r.state(), decision, canDecide,
                    route.target(), r.submittedAt()));
        }
        return out;
    }

    private Map<UUID, String> loadDepartmentNames(Set<UUID> deptIds) {
        if (deptIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select id, name from departments where id in (:ids)")
                .param("ids", deptIds)
                .query((rs, i) -> { map.put(rs.getObject("id", UUID.class), rs.getString("name")); return null; })
                .list();
        return map;
    }

    private Map<UUID, String> loadUserNames(Set<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select u.id, coalesce(e.full_name, u.username) as display_name from users u left join employees e on e.id = u.employee_id where u.id in (:ids)")
                .param("ids", userIds)
                .query((rs, i) -> { map.put(rs.getObject("id", UUID.class), rs.getString("display_name")); return null; })
                .list();
        return map;
    }

    private static final String CORRECTION_SELECT = """
            select c.id, c.employee_id, c.work_date, c.kind, c.old_in, c.old_out, c.new_in, c.new_out,
                   c.no_attendance, c.reason, c.state, c.decided_by, c.decided_at, c.decision_reason, c.submitted_at
            from attendance_corrections c
            """;

    private CorrectionRow mapCorrection(ResultSet rs, int rowNum) throws SQLException {
        return new CorrectionRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getDate("work_date").toLocalDate(),
                CorrectionKind.valueOf(rs.getString("kind")),
                rs.getTimestamp("old_in") == null ? null : rs.getTimestamp("old_in").toInstant(),
                rs.getTimestamp("old_out") == null ? null : rs.getTimestamp("old_out").toInstant(),
                rs.getTimestamp("new_in") == null ? null : rs.getTimestamp("new_in").toInstant(),
                rs.getTimestamp("new_out") == null ? null : rs.getTimestamp("new_out").toInstant(),
                rs.getBoolean("no_attendance"),
                rs.getString("reason"),
                CorrectionState.valueOf(rs.getString("state")),
                rs.getObject("decided_by", UUID.class),
                rs.getTimestamp("decided_at") == null ? null : rs.getTimestamp("decided_at").toInstant(),
                rs.getString("decision_reason"),
                rs.getTimestamp("submitted_at").toInstant());
    }

    private record EmpDateKey(UUID employeeId, LocalDate date) {}
    private record DayRow(UUID employeeId, LocalDate workDate, Instant effectiveIn, Instant effectiveOut,
            int lateGraceMinutes, String source) {}
    private record CorrectionRow(UUID id, UUID employeeId, LocalDate workDate, CorrectionKind kind,
            Instant oldIn, Instant oldOut, Instant newIn, Instant newOut, boolean noAttendance,
            String reason, CorrectionState state, UUID decidedBy, Instant decidedAt, String decisionReason,
            Instant submittedAt) {}
}
