package com.kit.hrms.modules.leave.service;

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
import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.common.workflow.RouteTarget;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.attendance.api.ScheduleDayRef;
import com.kit.hrms.modules.attendance.api.ScheduleKind;
import com.kit.hrms.modules.attendance.api.TimeInterval;
import com.kit.hrms.modules.attendance.api.WorkSchedules;
import com.kit.hrms.modules.attendance.service.WorkScheduleService;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeFilter;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.leave.api.ApprovedLeave;
import com.kit.hrms.modules.leave.api.AvailabilityProjectionSource;
import com.kit.hrms.modules.leave.api.AvailabilitySharing;
import com.kit.hrms.modules.leave.api.LeaveFigure;
import com.kit.hrms.modules.leave.api.LeaveFigureFilter;
import com.kit.hrms.modules.leave.api.LeaveFigures;
import com.kit.hrms.modules.leave.api.LeaveHalfRef;
import com.kit.hrms.modules.leave.api.LeavePeriodRef;
import com.kit.hrms.modules.leave.api.PublishedAvailability;
import com.kit.hrms.modules.leave.dto.LeaveDtos.ApproveLeaveRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.BulkOpeningRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.BulkOpeningResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CancellationRequestBody;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CancellationResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CancellationState;
import com.kit.hrms.modules.leave.dto.LeaveDtos.CreateLeaveRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.DayPart;
import com.kit.hrms.modules.leave.dto.LeaveDtos.DecideCancellationRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveBalanceResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveCalendarItem;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeavePreviewDay;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeavePreviewRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeavePreviewResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveRequestResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveState;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveTypeRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveTypeResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LeaveTypeStatus;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LedgerEntryRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LedgerEntryResponse;
import com.kit.hrms.modules.leave.dto.LeaveDtos.LedgerKind;
import com.kit.hrms.modules.leave.dto.LeaveDtos.RejectLeaveRequest;
import com.kit.hrms.modules.leave.dto.LeaveDtos.TeamLeaveOverlap;
import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import com.kit.hrms.modules.notification.api.NotificationType;
import com.kit.hrms.modules.organization.api.DecisionRoute;
import com.kit.hrms.modules.organization.api.DecisionRouter;
import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeaveService implements ApprovedLeave, LeaveFigures, AvailabilitySharing, AvailabilityProjectionSource {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal HALF = new BigDecimal("0.50");
    private static final BigDecimal ONE = new BigDecimal("1.00");

    private final JdbcClient jdbc;
    private final WorkSchedules workSchedules;
    private final EmployeeLookup employeeLookup;
    private final ReportingLines reportingLines;
    private final DecisionRouter decisionRouter;
    private final UserAccounts userAccounts;
    private final AppSettings appSettings;
    private final NotificationSender notificationSender;
    private final ExternalIds externalIds;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;

    public LeaveService(JdbcClient jdbc, WorkSchedules workSchedules, EmployeeLookup employeeLookup,
            ReportingLines reportingLines, DecisionRouter decisionRouter, UserAccounts userAccounts,
            AppSettings appSettings, NotificationSender notificationSender, ExternalIds externalIds,
            AccessScope accessScope, CurrentUser currentUser, AuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.workSchedules = workSchedules;
        this.employeeLookup = employeeLookup;
        this.reportingLines = reportingLines;
        this.decisionRouter = decisionRouter;
        this.userAccounts = userAccounts;
        this.appSettings = appSettings;
        this.notificationSender = notificationSender;
        this.externalIds = externalIds;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    // ---- Cross-module SPIs ----

    @Override
    @Transactional(readOnly = true)
    public List<LeaveHalfRef> approved(Collection<UUID> employeeIds, LocalDate from, LocalDate to) {
        if (employeeIds == null || employeeIds.isEmpty()) return List.of();
        Map<EmpDateKey, boolean[]> halves = new HashMap<>();
        jdbc.sql("""
                select h.employee_id, h.leave_date, h.half
                from leave_request_halves h
                join leave_requests r on r.id = h.leave_request_id
                where h.employee_id in (:empIds)
                  and h.leave_date between :from and :to
                  and h.active = true
                  and r.state = 'APPROVED'
                """)
                .param("empIds", employeeIds)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> {
                    EmpDateKey key = new EmpDateKey(
                            rs.getObject("employee_id", UUID.class),
                            rs.getDate("leave_date").toLocalDate());
                    boolean[] arr = halves.computeIfAbsent(key, k -> new boolean[2]);
                    int half = rs.getInt("half");
                    if (half == 1) arr[0] = true;
                    if (half == 2) arr[1] = true;
                    return null;
                }).list();
        return halves.entrySet().stream()
                .map(e -> new LeaveHalfRef(e.getKey().employeeId(), e.getKey().date(), e.getValue()[0], e.getValue()[1]))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeavePeriodRef> periods(Collection<UUID> employeeIds, LocalDate from, LocalDate to) {
        if (employeeIds == null || employeeIds.isEmpty()) return List.of();
        return jdbc.sql("""
                select r.employee_id, r.start_date, r.end_date, r.quantity, lt.name, lt.confidential
                from leave_requests r
                join leave_types lt on lt.id = r.leave_type_id
                where r.employee_id in (:empIds)
                  and r.state = 'APPROVED'
                  and r.start_date <= :to and r.end_date >= :from
                order by r.start_date asc
                """)
                .param("empIds", employeeIds)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> new LeavePeriodRef(
                        rs.getObject("employee_id", UUID.class),
                        rs.getDate("start_date").toLocalDate(),
                        rs.getDate("end_date").toLocalDate(),
                        scale2(rs.getBigDecimal("quantity")),
                        rs.getBoolean("confidential") ? null : rs.getString("name")))
                .list();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveFigure> forYear(LeaveFigureFilter filter) {
        StringBuilder sql = new StringBuilder("""
                select e.id as employee_id, e.department_id, lt.id as type_id, lt.name as type_name,
                       lt.confidential,
                       coalesce(sum(case when l.kind in ('DEBIT', 'REVERSAL') then -l.quantity else 0 end), 0) as used_days,
                       (select count(*) from leave_requests lr
                        where lr.employee_id = e.id and lr.leave_type_id = lt.id
                          and extract(year from lr.start_date) = :year
                          and lr.state = 'CANCELLED') as cancelled_count
                from leave_ledger_entries l
                join employees e on e.id = l.employee_id
                join leave_types lt on lt.id = l.leave_type_id
                where l.leave_year = :year
                """);
        Map<String, Object> params = new HashMap<>();
        params.put("year", filter.year());
        if (filter.departmentId() != null) {
            sql.append(" and e.department_id = :deptId");
            params.put("deptId", filter.departmentId());
        }
        if (filter.leaveTypeId() != null) {
            sql.append(" and lt.id = :typeId");
            params.put("typeId", filter.leaveTypeId());
        }
        sql.append(" group by e.id, e.department_id, lt.id, lt.name, lt.confidential");

        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        return q.query((rs, i) -> {
            boolean conf = rs.getBoolean("confidential");
            String name = (conf && !filter.confidentialAllowed()) ? "Restricted type" : rs.getString("type_name");
            return new LeaveFigure(
                    rs.getObject("employee_id", UUID.class),
                    rs.getObject("department_id", UUID.class),
                    name,
                    scale2(rs.getBigDecimal("used_days")),
                    rs.getInt("cancelled_count"));
        }).list();
    }

    @Override
    @Transactional
    public void shareOpenWindows(UUID employeeId) {
        jdbc.sql("""
                update availability_windows
                set shared = true
                where employee_id = :empId and shared = false and end_at > :now
                """)
                .param("empId", employeeId)
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublishedAvailability> capture() {
        return jdbc.sql("""
                select w.external_id, e.external_id as emp_ext_id, w.start_at, w.end_at,
                       w.status, w.revision, w.wire_updated_at
                from availability_windows w
                join employees e on e.id = w.employee_id
                where w.shared = true
                order by w.external_id asc
                """)
                .query((rs, i) -> new PublishedAvailability(
                        rs.getString("external_id"),
                        rs.getString("emp_ext_id"),
                        rs.getTimestamp("start_at").toInstant(),
                        rs.getTimestamp("end_at").toInstant(),
                        rs.getString("status"),
                        rs.getLong("revision"),
                        rs.getTimestamp("wire_updated_at").toInstant()))
                .list();
    }

    // ---- Leave types ----

    @Transactional(readOnly = true)
    public List<LeaveTypeResponse> listTypes() {
        boolean canManage = currentUser.has(Permissions.LEAVE_TYPE_MANAGE);
        boolean canReadAll = currentUser.has(Permissions.LEAVE_READ_ALL);
        String sql = "select id, code, name, balance_tracked, confidential, status, version from leave_types"
                + (!canManage && !canReadAll ? " where status = 'ACTIVE'" : "")
                + " order by code asc";
        List<LeaveTypeRow> rows = jdbc.sql(sql).query(this::mapType).list();
        Set<UUID> usedIds = new HashSet<>(jdbc.sql("select distinct leave_type_id from leave_requests")
                .query(UUID.class).list());
        return rows.stream().map(r -> new LeaveTypeResponse(r.id(), r.code(), r.name(), r.balanceTracked(),
                r.confidential(), r.status(), usedIds.contains(r.id()), r.version())).toList();
    }

    @Transactional
    public LeaveTypeResponse createType(LeaveTypeRequest request) {
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into leave_types (id, code, name, balance_tracked, confidential, status, created_at, updated_at, version)
                    values (:id, :code, :name, :tracked, :conf, 'ACTIVE', :now, :now, 0)
                    """)
                    .param("id", id)
                    .param("code", request.code().strip().toUpperCase())
                    .param("name", request.name().strip())
                    .param("tracked", request.balanceTracked())
                    .param("conf", request.confidential())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "A leave type with this code already exists.");
        }
        audit.record(AuditEntry.business("leave.type.create", "LeaveType", id, null,
                new FieldChange("code", null, request.code().strip().toUpperCase())));
        return getType(id);
    }

    @Transactional
    public LeaveTypeResponse updateType(UUID id, LeaveTypeRequest request) {
        LeaveTypeRow existing = findTypeOrThrow(id);
        if (request.version() == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required.");
        }
        boolean inUse = jdbc.sql("select exists(select 1 from leave_requests where leave_type_id = :id)")
                .param("id", id).query(Boolean.class).single();
        if (inUse && (existing.balanceTracked() != request.balanceTracked()
                || existing.confidential() != request.confidential())) {
            throw new AppException(LeaveErrorCode.LEAVE_TYPE_IN_USE);
        }
        int updated;
        try {
            updated = jdbc.sql("""
                    update leave_types
                    set code = :code, name = :name, balance_tracked = :tracked, confidential = :conf,
                        updated_at = :now, version = version + 1
                    where id = :id and version = :version
                    """)
                    .param("code", request.code().strip().toUpperCase())
                    .param("name", request.name().strip())
                    .param("tracked", request.balanceTracked())
                    .param("conf", request.confidential())
                    .param("now", Timestamp.from(clock.instant()))
                    .param("id", id)
                    .param("version", request.version())
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "A leave type with this code already exists.");
        }
        if (updated == 0) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        audit.record(AuditEntry.business("leave.type.update", "LeaveType", id, null,
                new FieldChange("name", existing.name(), request.name().strip())));
        return getType(id);
    }

    @Transactional
    public LeaveTypeResponse deactivateType(UUID id) {
        LeaveTypeRow existing = findTypeOrThrow(id);
        if (existing.status() == LeaveTypeStatus.INACTIVE) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This leave type is already inactive.");
        }
        jdbc.sql("update leave_types set status = 'INACTIVE', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
        audit.record(AuditEntry.business("leave.type.deactivate", "LeaveType", id, null,
                new FieldChange("status", "ACTIVE", "INACTIVE")));
        return getType(id);
    }

    // ---- Balances & Ledger ----

    @Transactional(readOnly = true)
    public PagedResponse<LeaveBalanceResponse> listBalances(int year, UUID employeeId, UUID departmentId,
            UUID leaveTypeId, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        boolean canConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);

        List<EmployeeRef> employees;
        if (employeeId != null) {
            employees = List.of(employeeLookup.get(employeeId));
        } else {
            employees = employeeLookup.findRegistered(new EmployeeFilter(departmentId, EmployeeStatus.ACTIVE));
        }
        List<LeaveTypeRow> types = jdbc.sql("""
                select id, code, name, balance_tracked, confidential, status, version
                from leave_types
                where balance_tracked = true
                """ + (leaveTypeId != null ? " and id = :typeId" : "")
                + (!canConf ? " and confidential = false" : "")
                + " order by code asc")
                .params(leaveTypeId != null ? Map.of("typeId", leaveTypeId) : Map.of())
                .query(this::mapType)
                .list();

        List<LeaveBalanceResponse> all = buildBalances(employees, types, year);
        Comparator<LeaveBalanceResponse> cmp = "employeeName,desc".equals(sort)
                ? Comparator.comparing((LeaveBalanceResponse b) -> b.employee().fullName(), Comparator.reverseOrder())
                : Comparator.comparing((LeaveBalanceResponse b) -> b.employee().fullName());
        all = all.stream().sorted(cmp.thenComparing(b -> b.leaveType().name())).toList();

        long total = all.size();
        int fromIdx = Math.min(safePage * safeSize, all.size());
        int toIdx = Math.min(fromIdx + safeSize, all.size());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(all.subList(fromIdx, toIdx),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public List<LeaveBalanceResponse> myBalances(int year) {
        EmployeeRef emp = employeeLookup.get(currentUser.employeeId());
        List<LeaveTypeRow> types = jdbc.sql("""
                select id, code, name, balance_tracked, confidential, status, version
                from leave_types where balance_tracked = true and status = 'ACTIVE' order by code asc
                """).query(this::mapType).list();
        return buildBalances(List.of(emp), types, year);
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> listLedger(UUID employeeId, UUID leaveTypeId, int year) {
        LeaveTypeRow type = findTypeOrThrow(leaveTypeId);
        if (type.confidential() && !currentUser.isSelf(employeeId) && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
            throw new ResourceNotFoundException();
        }
        return queryLedger(employeeId, leaveTypeId, year);
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> myLedger(UUID leaveTypeId, int year) {
        findTypeOrThrow(leaveTypeId);
        return queryLedger(currentUser.employeeId(), leaveTypeId, year);
    }

    @Transactional
    public LedgerEntryResponse recordOpening(LedgerEntryRequest request) {
        employeeLookup.get(request.employeeId());
        accessScope.requireNotSelf(request.employeeId());
        LeaveTypeRow type = findTypeOrThrow(request.leaveTypeId());
        if (!type.balanceTracked()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "This leave type does not track a balance.");
        }
        BigDecimal qty = scale2(request.quantity());
        if (qty.compareTo(ZERO) < 0) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Opening balance cannot be negative.");
        }
        lockEmployeeAndBalance(request.employeeId(), request.leaveTypeId(), request.year());
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into leave_ledger_entries (id, employee_id, leave_type_id, leave_year, kind,
                        quantity, actor_user_id, reason, created_at)
                    values (:id, :empId, :typeId, :year, 'OPENING', :qty, :actor, :reason, :now)
                    """)
                    .param("id", id)
                    .param("empId", request.employeeId())
                    .param("typeId", request.leaveTypeId())
                    .param("year", request.year())
                    .param("qty", qty)
                    .param("actor", currentUser.userId())
                    .param("reason", request.reason().strip())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(LeaveErrorCode.OPENING_EXISTS);
        }
        audit.record(AuditEntry.business("leave.ledger.opening", "LeaveLedgerEntry", id, request.employeeId(),
                new FieldChange("quantity", null, qty.toPlainString()),
                new FieldChange("year", null, request.year())));
        return queryLedger(request.employeeId(), request.leaveTypeId(), request.year()).stream()
                .filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public BulkOpeningResponse bulkOpenings(BulkOpeningRequest request) {
        LeaveTypeRow type = findTypeOrThrow(request.leaveTypeId());
        if (!type.balanceTracked()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "This leave type does not track a balance.");
        }
        BigDecimal qty = scale2(request.quantity());
        if (qty.compareTo(ZERO) < 0) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Opening balance cannot be negative.");
        }
        List<EmployeeRef> active = employeeLookup.findRegistered(
                new EmployeeFilter(null, EmployeeStatus.ACTIVE));
        Instant now = clock.instant();
        int created = 0;
        int skipped = 0;
        for (EmployeeRef emp : active) {
            if (currentUser.isSelf(emp.id())) {
                skipped++;
                continue;
            }
            int inserted = jdbc.sql("""
                    insert into leave_ledger_entries (id, employee_id, leave_type_id, leave_year, kind,
                        quantity, actor_user_id, reason, created_at)
                    values (:id, :empId, :typeId, :year, 'OPENING', :qty, :actor, :reason, :now)
                    on conflict (employee_id, leave_type_id, leave_year) where kind = 'OPENING' do nothing
                    """)
                    .param("id", UUID.randomUUID())
                    .param("empId", emp.id())
                    .param("typeId", request.leaveTypeId())
                    .param("year", request.year())
                    .param("qty", qty)
                    .param("actor", currentUser.userId())
                    .param("reason", request.reason().strip())
                    .param("now", Timestamp.from(now))
                    .update();
            if (inserted > 0) created++; else skipped++;
        }
        audit.record(AuditEntry.business("leave.ledger.bulk-opening", "LeaveType", request.leaveTypeId(), null,
                new FieldChange("year", null, request.year()),
                new FieldChange("created", 0, created),
                new FieldChange("skipped", 0, skipped)));
        return new BulkOpeningResponse(created, skipped);
    }

    @Transactional
    public LedgerEntryResponse recordAdjustment(LedgerEntryRequest request) {
        employeeLookup.get(request.employeeId());
        accessScope.requireNotSelf(request.employeeId());
        LeaveTypeRow type = findTypeOrThrow(request.leaveTypeId());
        if (!type.balanceTracked()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "This leave type does not track a balance.");
        }
        BigDecimal qty = scale2(request.quantity());
        if (qty.compareTo(ZERO) == 0) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Adjustment quantity cannot be zero.");
        }
        lockEmployeeAndBalance(request.employeeId(), request.leaveTypeId(), request.year());
        BigDecimal current = currentBalance(request.employeeId(), request.leaveTypeId(), request.year());
        if (current.add(qty).compareTo(ZERO) < 0) {
            throw new AppException(LeaveErrorCode.INSUFFICIENT_BALANCE);
        }
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into leave_ledger_entries (id, employee_id, leave_type_id, leave_year, kind,
                    quantity, actor_user_id, reason, created_at)
                values (:id, :empId, :typeId, :year, 'ADJUSTMENT', :qty, :actor, :reason, :now)
                """)
                .param("id", id)
                .param("empId", request.employeeId())
                .param("typeId", request.leaveTypeId())
                .param("year", request.year())
                .param("qty", qty)
                .param("actor", currentUser.userId())
                .param("reason", request.reason().strip())
                .param("now", Timestamp.from(now))
                .update();

        audit.record(AuditEntry.business("leave.ledger.adjustment", "LeaveLedgerEntry", id, request.employeeId(),
                new FieldChange("quantity", current.toPlainString(), current.add(qty).toPlainString())));
        return queryLedger(request.employeeId(), request.leaveTypeId(), request.year()).stream()
                .filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    // ---- Preview & Submit ----

    @Transactional(readOnly = true)
    public LeavePreviewResponse preview(LeavePreviewRequest request) {
        UUID empId = currentUser.employeeId();
        LeaveTypeRow type = findTypeOrThrow(request.leaveTypeId());
        Calculation calc = calculate(empId, type, request.startDate(), request.endDate(), request.dayPart());
        BigDecimal balance = type.balanceTracked() ? currentBalance(empId, type.id(), request.startDate().getYear()) : null;
        BigDecimal after = balance == null ? null : balance.subtract(calc.quantity());
        List<String> problems = new ArrayList<>(calc.problems());
        if (type.balanceTracked()) {
            if (!hasOpening(empId, type.id(), request.startDate().getYear())) {
                problems.add(LeaveErrorCode.NO_OPENING_BALANCE.name());
            } else if (balance != null && balance.compareTo(calc.quantity()) < 0) {
                problems.add(LeaveErrorCode.INSUFFICIENT_BALANCE.name());
            }
        }
        return new LeavePreviewResponse(calc.quantity(), calc.days(), balance, after, problems);
    }

    @Transactional
    public LeaveRequestResponse submit(CreateLeaveRequest request) {
        UUID empId = currentUser.employeeId();
        // Idempotent retry by requestKey
        Optional<LeaveRequestRow> existingByKey = jdbc.sql(REQ_SELECT
                        + " where r.employee_id = :empId and r.request_key = :key")
                .param("empId", empId)
                .param("key", request.requestKey())
                .query(this::mapRequest)
                .optional();
        if (existingByKey.isPresent()) {
            return toRequestResponses(List.of(existingByKey.get()), false).getFirst();
        }

        LeaveTypeRow type = findTypeOrThrow(request.leaveTypeId());
        if (type.status() != LeaveTypeStatus.ACTIVE) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This leave type is inactive.");
        }

        // Lock employee first (Rule 4)
        lockEmployee(empId);

        Calculation calc = calculate(empId, type, request.startDate(), request.endDate(), request.dayPart());
        if (!calc.problems().isEmpty()) {
            throw new AppException(LeaveErrorCode.valueOf(calc.problems().getFirst()));
        }
        int year = request.startDate().getYear();
        if (type.balanceTracked()) {
            if (!hasOpening(empId, type.id(), year)) {
                throw new AppException(LeaveErrorCode.NO_OPENING_BALANCE);
            }
            if (currentBalance(empId, type.id(), year).compareTo(calc.quantity()) < 0) {
                throw new AppException(LeaveErrorCode.INSUFFICIENT_BALANCE);
            }
        }

        UUID id = UUID.randomUUID();
        String externalId = externalIds.next(ExternalIdType.LEAVE_REQUEST);
        Instant now = clock.instant();
        jdbc.sql("""
                insert into leave_requests (id, external_id, request_key, employee_id, leave_type_id,
                    start_date, end_date, day_part, quantity, approver_note, private_reason,
                    state, submitted_at, updated_at, version)
                values (:id, :extId, :key, :empId, :typeId, :start, :end, :dayPart, :qty,
                    :note, :privReason, 'PENDING', :now, :now, 0)
                """)
                .param("id", id)
                .param("extId", externalId)
                .param("key", request.requestKey())
                .param("empId", empId)
                .param("typeId", type.id())
                .param("start", request.startDate())
                .param("end", request.endDate())
                .param("dayPart", request.dayPart().name())
                .param("qty", calc.quantity())
                .param("note", request.approverNote() == null ? null : request.approverNote().strip())
                .param("privReason", request.privateReason() == null ? null : request.privateReason().strip())
                .param("now", Timestamp.from(now))
                .update();

        try {
            for (LeavePreviewDay day : calc.days()) {
                if (day.quantity().compareTo(ZERO) <= 0) continue;
                List<Integer> halves = switch (request.dayPart()) {
                    case FULL -> List.of(1, 2);
                    case FIRST_HALF -> List.of(1);
                    case SECOND_HALF -> List.of(2);
                };
                for (int h : halves) {
                    jdbc.sql("""
                            insert into leave_request_halves (id, leave_request_id, employee_id, leave_date, half, active)
                            values (:id, :reqId, :empId, :date, :half, true)
                            """)
                            .param("id", UUID.randomUUID())
                            .param("reqId", id)
                            .param("empId", empId)
                            .param("date", day.date())
                            .param("half", h)
                            .update();
                }
            }
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(LeaveErrorCode.LEAVE_OVERLAP);
        }

        audit.record(AuditEntry.business("leave.request.submit", "LeaveRequest", id, empId,
                new FieldChange("quantity", null, calc.quantity().toPlainString())));

        DecisionRoute route = decisionRouter.route(empId, type.confidential());
        if (route.target() == RouteTarget.SUPERVISOR && route.supervisorEmployeeId() != null) {
            userAccounts.findByEmployeeId(route.supervisorEmployeeId()).ifPresent(sup ->
                    notificationSender.send(new NotificationCommand(
                            "leave.submitted:" + id,
                            NotificationType.LEAVE_SUBMITTED,
                            Set.of(sup.id()),
                            "Leave request waiting for decision",
                            "A team member submitted a leave request for your review.",
                            "/leave/requests/" + id)));
        }

        return toRequestResponses(List.of(findRequestOrThrow(id)), false).getFirst();
    }

    // ---- List & Detail ----

    @Transactional(readOnly = true)
    public List<LeaveRequestResponse> myRequests(Integer year, LeaveState state) {
        UUID empId = currentUser.employeeId();
        StringBuilder sql = new StringBuilder(REQ_SELECT + " where r.employee_id = :empId");
        Map<String, Object> params = new HashMap<>();
        params.put("empId", empId);
        if (year != null) {
            sql.append(" and extract(year from r.start_date) = :year");
            params.put("year", year);
        }
        if (state != null) {
            sql.append(" and r.state = :state");
            params.put("state", state.name());
        }
        sql.append(" order by r.submitted_at desc");
        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        return toRequestResponses(q.query(this::mapRequest).list(), false);
    }

    @Transactional(readOnly = true)
    public LeaveRequestResponse myRequestDetail(UUID id) {
        LeaveRequestRow row = findRequestOrThrow(id);
        if (!currentUser.isSelf(row.employeeId())) {
            throw new ResourceNotFoundException();
        }
        return toRequestResponses(List.of(row), true).getFirst();
    }

    @Transactional(readOnly = true)
    public PagedResponse<LeaveRequestResponse> listRequests(LeaveState state, UUID employeeId, UUID departmentId,
            UUID leaveTypeId, LocalDate from, LocalDate to, Boolean assignedToMe, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        boolean canConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);
        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.LEAVE_READ_ALL);
        if (scoped.isPresent() && scoped.get().isEmpty()) {
            return new PagedResponse<>(List.of(), new PagedResponse.PageMeta(safePage, safeSize, 0, 0));
        }

        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (scoped.isPresent()) {
            where.append(" and r.employee_id in (:scopeIds)");
            params.put("scopeIds", scoped.get());
        }
        // Confidential leave before approval is invisible without leave:confidential (Rule 9)
        if (!canConf) {
            where.append(" and (lt.confidential = false or r.state = 'APPROVED')");
        }
        if (state != null) {
            where.append(" and r.state = :state");
            params.put("state", state.name());
        }
        if (employeeId != null) {
            where.append(" and r.employee_id = :empId");
            params.put("empId", employeeId);
        }
        if (departmentId != null && scoped.isEmpty()) {
            where.append(" and exists(select 1 from employees e where e.id = r.employee_id and e.department_id = :deptId)");
            params.put("deptId", departmentId);
        }
        if (leaveTypeId != null) {
            where.append(" and r.leave_type_id = :typeId");
            params.put("typeId", leaveTypeId);
        }
        if (from != null) {
            where.append(" and r.end_date >= :from");
            params.put("from", from);
        }
        if (to != null) {
            where.append(" and r.start_date <= :to");
            params.put("to", to);
        }

        String orderBy = switch (sort == null ? "submittedAt,desc" : sort) {
            case "startDate,asc" -> " order by r.start_date asc, r.id asc";
            case "startDate,desc" -> " order by r.start_date desc, r.id desc";
            case "submittedAt,asc" -> " order by r.submitted_at asc, r.id asc";
            default -> " order by r.submitted_at desc, r.id desc";
        };

        var q = jdbc.sql(REQ_SELECT + where + orderBy);
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        List<LeaveRequestResponse> all = toRequestResponses(q.query(this::mapRequest).list(), false);
        if (Boolean.TRUE.equals(assignedToMe)) {
            all = all.stream().filter(r -> r.state() == LeaveState.PENDING && r.canDecide()).toList();
        }
        long total = all.size();
        int fromIdx = Math.min(safePage * safeSize, all.size());
        int toIdx = Math.min(fromIdx + safeSize, all.size());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(all.subList(fromIdx, toIdx),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public LeaveRequestResponse getRequestDetail(UUID id) {
        LeaveRequestRow row = findRequestOrThrow(id);
        if (!currentUser.isSelf(row.employeeId())) {
            accessScope.requireEmployee(row.employeeId(), Permissions.LEAVE_READ_ALL, Permissions.LEAVE_READ_TEAM);
            if (row.confidential() && row.state() != LeaveState.APPROVED
                    && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
                throw new ResourceNotFoundException();
            }
        }
        return toRequestResponses(List.of(row), true).getFirst();
    }

    // ---- Decisions ----

    @Transactional
    public LeaveRequestResponse withdraw(UUID id) {
        UUID empId = currentUser.employeeId();
        lockEmployee(empId);
        LeaveRequestRow row = findRequestOrThrow(id);
        if (!row.employeeId().equals(empId)) {
            throw new ResourceNotFoundException();
        }
        if (row.state() != LeaveState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a pending leave request can be withdrawn.");
        }
        jdbc.sql("update leave_requests set state = 'WITHDRAWN', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
        jdbc.sql("update leave_request_halves set active = false where leave_request_id = :id")
                .param("id", id).update();
        audit.record(AuditEntry.business("leave.request.withdraw", "LeaveRequest", id, empId,
                new FieldChange("state", "PENDING", "WITHDRAWN")));
        return toRequestResponses(List.of(findRequestOrThrow(id)), false).getFirst();
    }

    @Transactional
    public LeaveRequestResponse approve(UUID id, ApproveLeaveRequest request) {
        LeaveRequestRow initial = findRequestOrThrow(id);
        accessScope.requireNotSelf(initial.employeeId());
        if (initial.confidential() && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
            throw new ResourceNotFoundException();
        }
        try {
            decisionRouter.requireDecisionMaker(initial.employeeId(), initial.confidential(), request.takeoverReason());
        } catch (AppException ex) {
            if (ex.code() == CommonErrorCode.ACCESS_DENIED) {
                throw new AppException(LeaveErrorCode.NOT_DECISION_MAKER);
            }
            throw ex;
        }

        int year = initial.startDate().getYear();
        lockEmployeeAndBalance(initial.employeeId(), initial.leaveTypeId(), year);
        LeaveRequestRow row = findRequestOrThrow(id);

        // Idempotent repeated decision by same authorized actor (Rule 10)
        if (row.state() == LeaveState.APPROVED && currentUser.userId().equals(row.decidedBy())) {
            return toRequestResponses(List.of(row), true).getFirst();
        }
        if (row.state() != LeaveState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This leave request has already been decided.");
        }
        if (row.version() != request.version()) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }

        EmployeeRef emp = employeeLookup.get(row.employeeId());
        if (emp.status() != EmployeeStatus.ACTIVE) {
            throw new AppException(LeaveErrorCode.EMPLOYEE_NOT_ACTIVE);
        }

        LeaveTypeRow type = findTypeOrThrow(row.leaveTypeId());
        Calculation calc = calculate(row.employeeId(), type, row.startDate(), row.endDate(), row.dayPart());
        BigDecimal expected = scale2(request.expectedQuantity());
        if (calc.quantity().compareTo(expected) != 0) {
            throw new AppException(LeaveErrorCode.LEAVE_QUANTITY_CHANGED,
                    "Leave quantity changed to " + calc.quantity().toPlainString() + ".");
        }
        if (type.balanceTracked()) {
            if (!hasOpening(row.employeeId(), type.id(), year)) {
                throw new AppException(LeaveErrorCode.NO_OPENING_BALANCE);
            }
            if (currentBalance(row.employeeId(), type.id(), year).compareTo(calc.quantity()) < 0) {
                throw new AppException(LeaveErrorCode.INSUFFICIENT_BALANCE);
            }
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update leave_requests
                set state = 'APPROVED', quantity = :qty, decided_by = :actor, decided_at = :now,
                    takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("qty", calc.quantity())
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("takeover", request.takeoverReason() == null ? null : request.takeoverReason().strip())
                .param("id", id)
                .update();

        // Atomic debit
        jdbc.sql("""
                insert into leave_ledger_entries (id, employee_id, leave_type_id, leave_year, kind,
                    quantity, leave_request_id, actor_user_id, reason, created_at)
                values (:id, :empId, :typeId, :year, 'DEBIT', :qty, :reqId, :actor, 'Approved leave', :now)
                """)
                .param("id", UUID.randomUUID())
                .param("empId", row.employeeId())
                .param("typeId", row.leaveTypeId())
                .param("year", year)
                .param("qty", calc.quantity().negate())
                .param("reqId", id)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .update();

        // Atomic availability window
        Instant[] windowBounds = computeWindowBounds(row.employeeId(), row.startDate(), row.endDate(), row.dayPart());
        jdbc.sql("""
                insert into availability_windows (id, external_id, leave_request_id, employee_id,
                    start_at, end_at, status, revision, wire_updated_at, shared)
                values (:id, :extId, :reqId, :empId, :startAt, :endAt, 'UNAVAILABLE', 1, :now, :shared)
                """)
                .param("id", UUID.randomUUID())
                .param("extId", externalIds.next(ExternalIdType.AVAILABILITY))
                .param("reqId", id)
                .param("empId", row.employeeId())
                .param("startAt", Timestamp.from(windowBounds[0]))
                .param("endAt", Timestamp.from(windowBounds[1]))
                .param("now", Timestamp.from(now))
                .param("shared", emp.academicScheduling())
                .update();

        audit.record(AuditEntry.business("leave.request.approve", "LeaveRequest", id, row.employeeId(),
                new FieldChange("state", "PENDING", "APPROVED"),
                new FieldChange("quantity", null, calc.quantity().toPlainString())));

        notifyRequester(row.employeeId(), "leave.decided:" + id, NotificationType.LEAVE_DECIDED,
                "Leave request decided", "Your leave request was decided.", "/me/leave/" + id);

        return toRequestResponses(List.of(findRequestOrThrow(id)), true).getFirst();
    }

    @Transactional
    public LeaveRequestResponse reject(UUID id, RejectLeaveRequest request) {
        LeaveRequestRow initial = findRequestOrThrow(id);
        accessScope.requireNotSelf(initial.employeeId());
        if (initial.confidential() && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
            throw new ResourceNotFoundException();
        }
        try {
            decisionRouter.requireDecisionMaker(initial.employeeId(), initial.confidential(), request.takeoverReason());
        } catch (AppException ex) {
            if (ex.code() == CommonErrorCode.ACCESS_DENIED) {
                throw new AppException(LeaveErrorCode.NOT_DECISION_MAKER);
            }
            throw ex;
        }

        lockEmployee(initial.employeeId());
        LeaveRequestRow row = findRequestOrThrow(id);
        if (row.state() == LeaveState.REJECTED && currentUser.userId().equals(row.decidedBy())) {
            return toRequestResponses(List.of(row), true).getFirst();
        }
        if (row.state() != LeaveState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This leave request has already been decided.");
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update leave_requests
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
        jdbc.sql("update leave_request_halves set active = false where leave_request_id = :id")
                .param("id", id).update();

        audit.record(AuditEntry.business("leave.request.reject", "LeaveRequest", id, row.employeeId(),
                new FieldChange("state", "PENDING", "REJECTED")));

        notifyRequester(row.employeeId(), "leave.decided:" + id, NotificationType.LEAVE_DECIDED,
                "Leave request decided", "Your leave request was decided.", "/me/leave/" + id);

        return toRequestResponses(List.of(findRequestOrThrow(id)), true).getFirst();
    }

    // ---- Cancellations ----

    @Transactional
    public CancellationResponse requestCancellation(UUID leaveRequestId, CancellationRequestBody body) {
        UUID empId = currentUser.employeeId();
        LeaveRequestRow row = findRequestOrThrow(leaveRequestId);
        if (!row.employeeId().equals(empId)) {
            throw new ResourceNotFoundException();
        }
        if (row.state() != LeaveState.APPROVED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only approved leave can be cancelled.");
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), WorkScheduleService.CAMPUS_ZONE);
        if (!today.isBefore(row.startDate())) {
            throw new AppException(LeaveErrorCode.LEAVE_ALREADY_STARTED);
        }

        UUID cid = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into leave_cancellations (id, leave_request_id, requested_by, direct, reason,
                        state, created_at, updated_at, version)
                    values (:id, :reqId, :actor, false, :reason, 'PENDING', :now, :now, 0)
                    """)
                    .param("id", cid)
                    .param("reqId", leaveRequestId)
                    .param("actor", currentUser.userId())
                    .param("reason", body.reason().strip())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(LeaveErrorCode.CANCELLATION_PENDING);
        }

        audit.record(AuditEntry.business("leave.cancellation.submit", "LeaveCancellation", cid, empId));

        DecisionRoute route = decisionRouter.route(empId, row.confidential());
        if (route.target() == RouteTarget.SUPERVISOR && route.supervisorEmployeeId() != null) {
            userAccounts.findByEmployeeId(route.supervisorEmployeeId()).ifPresent(sup ->
                    notificationSender.send(new NotificationCommand(
                            "leave.cancellation.submitted:" + cid,
                            NotificationType.LEAVE_CANCELLATION_SUBMITTED,
                            Set.of(sup.id()),
                            "Leave cancellation waiting for decision",
                            "A team member requested cancellation of an approved leave.",
                            "/leave/approvals")));
        }

        return toCancellationResponses(List.of(findCancellationOrThrow(cid))).getFirst();
    }

    @Transactional
    public LeaveRequestResponse directCancel(UUID leaveRequestId, CancellationRequestBody body) {
        LeaveRequestRow initial = findRequestOrThrow(leaveRequestId);
        accessScope.requireNotSelf(initial.employeeId());
        if (initial.confidential() && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
            throw new ResourceNotFoundException();
        }
        int year = initial.startDate().getYear();
        lockEmployeeAndBalance(initial.employeeId(), initial.leaveTypeId(), year);
        LeaveRequestRow row = findRequestOrThrow(leaveRequestId);
        if (row.state() != LeaveState.APPROVED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only approved leave can be cancelled.");
        }

        Instant now = clock.instant();
        UUID cid = UUID.randomUUID();
        // Close any pending cancellation request first
        jdbc.sql("""
                update leave_cancellations
                set state = 'ACCEPTED', decided_by = :actor, decided_at = :now, updated_at = :now, version = version + 1
                where leave_request_id = :reqId and state = 'PENDING'
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reqId", leaveRequestId)
                .update();

        jdbc.sql("""
                insert into leave_cancellations (id, leave_request_id, requested_by, direct, reason,
                    state, decided_by, decided_at, decision_reason, created_at, updated_at, version)
                values (:id, :reqId, :actor, true, :reason, 'ACCEPTED', :actor, :now, :reason, :now, :now, 0)
                """)
                .param("id", cid)
                .param("reqId", leaveRequestId)
                .param("actor", currentUser.userId())
                .param("reason", body.reason().strip())
                .param("now", Timestamp.from(now))
                .update();

        performCancellationEffects(row, now, "Direct HR cancellation");

        audit.record(AuditEntry.business("leave.request.cancel", "LeaveRequest", leaveRequestId, row.employeeId(),
                new FieldChange("state", "APPROVED", "CANCELLED")));

        notifyRequester(row.employeeId(), "leave.cancellation.decided:" + cid,
                NotificationType.LEAVE_CANCELLATION_DECIDED,
                "Leave cancellation decided", "Your approved leave was cancelled.", "/me/leave/" + leaveRequestId);

        return toRequestResponses(List.of(findRequestOrThrow(leaveRequestId)), true).getFirst();
    }

    @Transactional(readOnly = true)
    public List<CancellationResponse> listCancellations(CancellationState state, Boolean assignedToMe) {
        boolean canConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);
        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.LEAVE_READ_ALL);
        if (scoped.isPresent() && scoped.get().isEmpty()) {
            return List.of();
        }
        StringBuilder sql = new StringBuilder(CANCEL_SELECT + " where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (scoped.isPresent()) {
            sql.append(" and r.employee_id in (:scopeIds)");
            params.put("scopeIds", scoped.get());
        }
        if (!canConf) {
            sql.append(" and lt.confidential = false");
        }
        if (state != null) {
            sql.append(" and c.state = :state");
            params.put("state", state.name());
        }
        sql.append(" order by c.created_at desc");
        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        List<CancellationResponse> list = toCancellationResponses(q.query(this::mapCancellation).list());
        if (Boolean.TRUE.equals(assignedToMe)) {
            list = list.stream().filter(c -> c.state() == CancellationState.PENDING && c.canDecide()).toList();
        }
        return list;
    }

    @Transactional
    public CancellationResponse acceptCancellation(UUID cancellationId, DecideCancellationRequest request) {
        CancellationRow initial = findCancellationOrThrow(cancellationId);
        LeaveRequestRow leaveInit = findRequestOrThrow(initial.leaveRequestId());
        accessScope.requireNotSelf(leaveInit.employeeId());
        if (leaveInit.confidential() && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
            throw new ResourceNotFoundException();
        }
        String takeover = request == null ? null : request.takeoverReason();
        try {
            decisionRouter.requireDecisionMaker(leaveInit.employeeId(), leaveInit.confidential(), takeover);
        } catch (AppException ex) {
            if (ex.code() == CommonErrorCode.ACCESS_DENIED) {
                throw new AppException(LeaveErrorCode.NOT_DECISION_MAKER);
            }
            throw ex;
        }

        int year = leaveInit.startDate().getYear();
        lockEmployeeAndBalance(leaveInit.employeeId(), leaveInit.leaveTypeId(), year);
        CancellationRow cancel = findCancellationOrThrow(cancellationId);
        LeaveRequestRow leave = findRequestOrThrow(cancel.leaveRequestId());

        // Idempotent repeated accept by same actor (Rule 10 + acceptance test FR-HRMS-10-07)
        if (cancel.state() == CancellationState.ACCEPTED && currentUser.userId().equals(cancel.decidedBy())) {
            return toCancellationResponses(List.of(cancel)).getFirst();
        }
        if (cancel.state() != CancellationState.PENDING || leave.state() != LeaveState.APPROVED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This cancellation has already been decided.");
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update leave_cancellations
                set state = 'ACCEPTED', decided_by = :actor, decided_at = :now,
                    decision_reason = :reason, takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reason", request == null || request.reason() == null ? null : request.reason().strip())
                .param("takeover", takeover == null ? null : takeover.strip())
                .param("id", cancellationId)
                .update();

        performCancellationEffects(leave, now, "Accepted leave cancellation");

        audit.record(AuditEntry.business("leave.cancellation.accept", "LeaveCancellation", cancellationId,
                leave.employeeId(), new FieldChange("state", "PENDING", "ACCEPTED")));

        notifyRequester(leave.employeeId(), "leave.cancellation.decided:" + cancellationId,
                NotificationType.LEAVE_CANCELLATION_DECIDED,
                "Leave cancellation decided", "Your leave cancellation request was decided.",
                "/me/leave/" + leave.id());

        return toCancellationResponses(List.of(findCancellationOrThrow(cancellationId))).getFirst();
    }

    @Transactional
    public CancellationResponse declineCancellation(UUID cancellationId, DecideCancellationRequest request) {
        CancellationRow initial = findCancellationOrThrow(cancellationId);
        LeaveRequestRow leaveInit = findRequestOrThrow(initial.leaveRequestId());
        accessScope.requireNotSelf(leaveInit.employeeId());
        if (leaveInit.confidential() && !currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
            throw new ResourceNotFoundException();
        }
        if (request == null || request.reason() == null || request.reason().isBlank()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "A reason is required to decline cancellation.");
        }
        try {
            decisionRouter.requireDecisionMaker(leaveInit.employeeId(), leaveInit.confidential(),
                    request.takeoverReason());
        } catch (AppException ex) {
            if (ex.code() == CommonErrorCode.ACCESS_DENIED) {
                throw new AppException(LeaveErrorCode.NOT_DECISION_MAKER);
            }
            throw ex;
        }

        lockEmployee(leaveInit.employeeId());
        CancellationRow cancel = findCancellationOrThrow(cancellationId);
        if (cancel.state() == CancellationState.DECLINED && currentUser.userId().equals(cancel.decidedBy())) {
            return toCancellationResponses(List.of(cancel)).getFirst();
        }
        if (cancel.state() != CancellationState.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This cancellation has already been decided.");
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update leave_cancellations
                set state = 'DECLINED', decided_by = :actor, decided_at = :now,
                    decision_reason = :reason, takeover_reason = :takeover, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId())
                .param("now", Timestamp.from(now))
                .param("reason", request.reason().strip())
                .param("takeover", request.takeoverReason() == null ? null : request.takeoverReason().strip())
                .param("id", cancellationId)
                .update();

        audit.record(AuditEntry.business("leave.cancellation.decline", "LeaveCancellation", cancellationId,
                leaveInit.employeeId(), new FieldChange("state", "PENDING", "DECLINED")));

        notifyRequester(leaveInit.employeeId(), "leave.cancellation.decided:" + cancellationId,
                NotificationType.LEAVE_CANCELLATION_DECIDED,
                "Leave cancellation decided", "Your leave cancellation request was decided.",
                "/me/leave/" + leaveInit.id());

        return toCancellationResponses(List.of(findCancellationOrThrow(cancellationId))).getFirst();
    }

    // ---- Leave Calendar (LV-07, kept extra #2) ----

    @Transactional(readOnly = true)
    public List<LeaveCalendarItem> leaveCalendar(LocalDate from, LocalDate to, UUID departmentId) {
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) + 1 > 62) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "Leave calendar range must be valid and at most 62 days.");
        }
        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.LEAVE_READ_ALL);
        if (scoped.isPresent() && scoped.get().isEmpty()) {
            return List.of();
        }
        boolean canConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);

        StringBuilder sql = new StringBuilder("""
                select r.id, r.employee_id, r.start_date, r.end_date, r.day_part, r.state
                from leave_requests r
                join leave_types lt on lt.id = r.leave_type_id
                where r.state in ('PENDING', 'APPROVED')
                  and r.start_date <= :to and r.end_date >= :from
                """);
        Map<String, Object> params = new HashMap<>();
        params.put("from", from);
        params.put("to", to);
        if (scoped.isPresent()) {
            sql.append(" and r.employee_id in (:scopeIds)");
            params.put("scopeIds", scoped.get());
        }
        if (departmentId != null && scoped.isEmpty()) {
            sql.append(" and exists(select 1 from employees e where e.id = r.employee_id and e.department_id = :deptId)");
            params.put("deptId", departmentId);
        }
        if (!canConf) {
            sql.append(" and (lt.confidential = false or r.state = 'APPROVED')");
        }
        sql.append(" order by r.start_date asc, r.id asc");

        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());

        record CalRow(UUID id, UUID empId, LocalDate start, LocalDate end, DayPart dayPart, LeaveState state) {}
        List<CalRow> rows = q.query((rs, i) -> new CalRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date").toLocalDate(),
                DayPart.valueOf(rs.getString("day_part")),
                LeaveState.valueOf(rs.getString("state")))).list();

        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(rows.stream().map(CalRow::empId).collect(Collectors.toSet()));
        Map<UUID, String> deptNames = loadDepartmentNames(emps.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));

        return rows.stream().map(r -> {
            EmployeeRef e = emps.get(r.empId());
            EmployeeSummary sum = e == null ? new EmployeeSummary(r.empId(), "", "", null, null)
                    : new EmployeeSummary(e.id(), e.staffNo(), e.fullName(),
                            e.departmentId() == null ? null : deptNames.get(e.departmentId()), e.positionTitle());
            return new LeaveCalendarItem(r.id(), sum, r.start(), r.end(), r.dayPart(), r.state());
        }).toList();
    }

    // ---- Internal Helpers ----

    private void performCancellationEffects(LeaveRequestRow leave, Instant now, String reason) {
        jdbc.sql("update leave_requests set state = 'CANCELLED', updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(now))
                .param("id", leave.id())
                .update();
        jdbc.sql("update leave_request_halves set active = false where leave_request_id = :id")
                .param("id", leave.id())
                .update();
        // Atomic reversal equal to debit
        jdbc.sql("""
                insert into leave_ledger_entries (id, employee_id, leave_type_id, leave_year, kind,
                    quantity, leave_request_id, actor_user_id, reason, created_at)
                values (:id, :empId, :typeId, :year, 'REVERSAL', :qty, :reqId, :actor, :reason, :now)
                """)
                .param("id", UUID.randomUUID())
                .param("empId", leave.employeeId())
                .param("typeId", leave.leaveTypeId())
                .param("year", leave.startDate().getYear())
                .param("qty", scale2(leave.quantity()))
                .param("reqId", leave.id())
                .param("actor", currentUser.userId())
                .param("reason", reason)
                .param("now", Timestamp.from(now))
                .update();
        // Atomic window cancellation (next revision, same times, shared unchanged)
        jdbc.sql("""
                update availability_windows
                set status = 'CANCELLED', revision = revision + 1, wire_updated_at = :now
                where leave_request_id = :reqId
                """)
                .param("now", Timestamp.from(now))
                .param("reqId", leave.id())
                .update();
    }

    private Instant[] computeWindowBounds(UUID employeeId, LocalDate startDate, LocalDate endDate, DayPart dayPart) {
        if (dayPart == DayPart.FULL) {
            Instant startAt = startDate.atStartOfDay(WorkScheduleService.CAMPUS_ZONE).toInstant();
            Instant endAt = endDate.plusDays(1).atStartOfDay(WorkScheduleService.CAMPUS_ZONE).toInstant();
            return new Instant[] { startAt, endAt };
        }
        ScheduleDayRef day = workSchedules.resolve(employeeId, startDate, startDate).getFirst();
        if (day.intervals().size() != 2) {
            throw new AppException(LeaveErrorCode.HALF_DAY_NOT_POSSIBLE);
        }
        TimeInterval interval = dayPart == DayPart.FIRST_HALF ? day.intervals().get(0) : day.intervals().get(1);
        return new Instant[] {
                startDate.atTime(interval.start()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant(),
                startDate.atTime(interval.end()).atZone(WorkScheduleService.CAMPUS_ZONE).toInstant()
        };
    }

    private Calculation calculate(UUID employeeId, LeaveTypeRow type, LocalDate start, LocalDate end, DayPart dayPart) {
        List<String> problems = new ArrayList<>();
        if (end.isBefore(start)) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "End date must be on or after start date.");
        }
        if (start.getYear() != end.getYear()) {
            problems.add(LeaveErrorCode.LEAVE_CROSSES_YEAR.name());
            return new Calculation(ZERO, List.of(), problems);
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), WorkScheduleService.CAMPUS_ZONE);
        int maxBackdate = appSettings.getInt("leave.max-backdate-days");
        if (start.isBefore(today.minusDays(maxBackdate))) {
            problems.add(LeaveErrorCode.LEAVE_TOO_LATE.name());
        }
        if (dayPart != DayPart.FULL && !start.equals(end)) {
            problems.add(LeaveErrorCode.HALF_DAY_NOT_POSSIBLE.name());
            return new Calculation(ZERO, List.of(), problems);
        }

        List<ScheduleDayRef> schedDays = workSchedules.resolve(employeeId, start, end);
        List<LeavePreviewDay> previewDays = new ArrayList<>();
        BigDecimal total = ZERO;
        boolean missingSchedule = false;

        for (ScheduleDayRef d : schedDays) {
            if (d.kind() == ScheduleKind.NOT_SCHEDULED) {
                missingSchedule = true;
                previewDays.add(new LeavePreviewDay(d.date(), d.kind().name(), ZERO));
            } else if (d.kind() == ScheduleKind.NON_WORKING) {
                previewDays.add(new LeavePreviewDay(d.date(), d.kind().name(), ZERO));
            } else {
                if (dayPart != DayPart.FULL) {
                    if (d.intervals().size() != 2) {
                        problems.add(LeaveErrorCode.HALF_DAY_NOT_POSSIBLE.name());
                        previewDays.add(new LeavePreviewDay(d.date(), d.kind().name(), ZERO));
                    } else {
                        total = total.add(HALF);
                        previewDays.add(new LeavePreviewDay(d.date(), d.kind().name(), HALF));
                    }
                } else {
                    total = total.add(ONE);
                    previewDays.add(new LeavePreviewDay(d.date(), d.kind().name(), ONE));
                }
            }
        }
        if (missingSchedule) {
            problems.add(LeaveErrorCode.NO_WORK_SCHEDULE.name());
        }
        if (total.compareTo(ZERO) <= 0 && !missingSchedule && !problems.contains(LeaveErrorCode.HALF_DAY_NOT_POSSIBLE.name())) {
            problems.add(LeaveErrorCode.NO_WORKING_DAYS.name());
        }
        return new Calculation(scale2(total), previewDays, problems);
    }

    private void lockEmployee(UUID employeeId) {
        jdbc.sql("select id from employees where id = :id for update")
                .param("id", employeeId)
                .query(UUID.class)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void lockEmployeeAndBalance(UUID employeeId, UUID leaveTypeId, int year) {
        lockEmployee(employeeId);
        jdbc.sql("""
                insert into leave_balance_locks (employee_id, leave_type_id, leave_year)
                values (:empId, :typeId, :year)
                on conflict do nothing
                """)
                .param("empId", employeeId)
                .param("typeId", leaveTypeId)
                .param("year", year)
                .update();
        jdbc.sql("""
                select 1 from leave_balance_locks
                where employee_id = :empId and leave_type_id = :typeId and leave_year = :year
                for update
                """)
                .param("empId", employeeId)
                .param("typeId", leaveTypeId)
                .param("year", year)
                .query(Integer.class)
                .single();
    }

    private boolean hasOpening(UUID employeeId, UUID leaveTypeId, int year) {
        return jdbc.sql("""
                select exists(select 1 from leave_ledger_entries
                where employee_id = :empId and leave_type_id = :typeId and leave_year = :year and kind = 'OPENING')
                """)
                .param("empId", employeeId)
                .param("typeId", leaveTypeId)
                .param("year", year)
                .query(Boolean.class)
                .single();
    }

    private BigDecimal currentBalance(UUID employeeId, UUID leaveTypeId, int year) {
        BigDecimal sum = jdbc.sql("""
                select coalesce(sum(quantity), 0)
                from leave_ledger_entries
                where employee_id = :empId and leave_type_id = :typeId and leave_year = :year
                """)
                .param("empId", employeeId)
                .param("typeId", leaveTypeId)
                .param("year", year)
                .query(BigDecimal.class)
                .single();
        return scale2(sum);
    }

    private List<LeaveBalanceResponse> buildBalances(List<EmployeeRef> employees, List<LeaveTypeRow> types, int year) {
        if (employees.isEmpty() || types.isEmpty()) return List.of();
        Set<UUID> empIds = employees.stream().map(EmployeeRef::id).collect(Collectors.toSet());
        Set<UUID> typeIds = types.stream().map(LeaveTypeRow::id).collect(Collectors.toSet());
        Map<UUID, String> deptNames = loadDepartmentNames(employees.stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));

        record Key(UUID empId, UUID typeId) {}
        Map<Key, BigDecimal[]> ledgerSums = new HashMap<>(); // [opening, adjusted, used, available]
        jdbc.sql("""
                select employee_id, leave_type_id,
                       coalesce(sum(case when kind = 'OPENING' then quantity else 0 end), 0) as opening,
                       coalesce(sum(case when kind = 'ADJUSTMENT' then quantity else 0 end), 0) as adjusted,
                       coalesce(sum(case when kind in ('DEBIT', 'REVERSAL') then -quantity else 0 end), 0) as used,
                       coalesce(sum(quantity), 0) as avail
                from leave_ledger_entries
                where employee_id in (:empIds) and leave_type_id in (:typeIds) and leave_year = :year
                group by employee_id, leave_type_id
                """)
                .param("empIds", empIds)
                .param("typeIds", typeIds)
                .param("year", year)
                .query((rs, i) -> {
                    ledgerSums.put(new Key(rs.getObject("employee_id", UUID.class),
                            rs.getObject("leave_type_id", UUID.class)),
                            new BigDecimal[] {
                                    scale2(rs.getBigDecimal("opening")),
                                    scale2(rs.getBigDecimal("adjusted")),
                                    scale2(rs.getBigDecimal("used")),
                                    scale2(rs.getBigDecimal("avail"))
                            });
                    return null;
                }).list();

        Map<Key, BigDecimal> pendingSums = new HashMap<>();
        jdbc.sql("""
                select employee_id, leave_type_id, coalesce(sum(quantity), 0) as req
                from leave_requests
                where employee_id in (:empIds) and leave_type_id in (:typeIds)
                  and extract(year from start_date) = :year and state = 'PENDING'
                group by employee_id, leave_type_id
                """)
                .param("empIds", empIds)
                .param("typeIds", typeIds)
                .param("year", year)
                .query((rs, i) -> {
                    pendingSums.put(new Key(rs.getObject("employee_id", UUID.class),
                            rs.getObject("leave_type_id", UUID.class)), scale2(rs.getBigDecimal("req")));
                    return null;
                }).list();

        List<LeaveBalanceResponse> out = new ArrayList<>();
        for (EmployeeRef emp : employees) {
            EmployeeSummary sum = new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(),
                    emp.departmentId() == null ? null : deptNames.get(emp.departmentId()), emp.positionTitle());
            for (LeaveTypeRow t : types) {
                Key k = new Key(emp.id(), t.id());
                BigDecimal[] nums = ledgerSums.getOrDefault(k, new BigDecimal[] { ZERO, ZERO, ZERO, ZERO });
                BigDecimal req = pendingSums.getOrDefault(k, ZERO);
                out.add(new LeaveBalanceResponse(
                        emp.id() + ":" + t.id() + ":" + year,
                        sum, new Ref(t.id(), t.name()), year,
                        nums[3], req, nums[2], nums[0], nums[1]));
            }
        }
        return out;
    }

    private List<LedgerEntryResponse> queryLedger(UUID employeeId, UUID leaveTypeId, int year) {
        return jdbc.sql("""
                select l.id, l.kind, l.quantity, l.leave_request_id, l.actor_user_id,
                       coalesce(e.full_name, u.username) as actor_name, l.reason, l.created_at
                from leave_ledger_entries l
                left join users u on u.id = l.actor_user_id
                left join employees e on e.id = u.employee_id
                where l.employee_id = :empId and l.leave_type_id = :typeId and l.leave_year = :year
                order by l.created_at desc, l.id desc
                """)
                .param("empId", employeeId)
                .param("typeId", leaveTypeId)
                .param("year", year)
                .query((rs, i) -> {
                    UUID actorId = rs.getObject("actor_user_id", UUID.class);
                    Ref actor = actorId == null ? null : new Ref(actorId, rs.getString("actor_name"));
                    return new LedgerEntryResponse(
                            rs.getObject("id", UUID.class),
                            LedgerKind.valueOf(rs.getString("kind")),
                            scale2(rs.getBigDecimal("quantity")),
                            rs.getObject("leave_request_id", UUID.class),
                            actor,
                            rs.getString("reason"),
                            rs.getTimestamp("created_at").toInstant());
                })
                .list();
    }

    private List<LeaveRequestResponse> toRequestResponses(List<LeaveRequestRow> rows, boolean includeDetail) {
        if (rows.isEmpty()) return List.of();
        Set<UUID> empIds = rows.stream().map(LeaveRequestRow::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = loadDepartmentNames(emps.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<UUID, String> userNames = loadUserNames(rows.stream()
                .map(LeaveRequestRow::decidedBy).filter(Objects::nonNull).collect(Collectors.toSet()));

        List<UUID> reqIds = rows.stream().map(LeaveRequestRow::id).toList();
        Map<UUID, CancellationResponse> latestCancels = new HashMap<>();
        List<CancellationRow> cancelRows = jdbc.sql(CANCEL_SELECT
                + " where c.leave_request_id in (:ids) order by c.created_at desc")
                .param("ids", reqIds)
                .query(this::mapCancellation)
                .list();
        Map<UUID, CancellationResponse> mappedCancels = new LinkedHashMap<>();
        for (CancellationResponse cr : toCancellationResponses(cancelRows)) {
            mappedCancels.putIfAbsent(cr.leaveRequestId(), cr);
        }
        latestCancels.putAll(mappedCancels);

        UUID callerEmpId = currentUser.get().employeeId();
        boolean callerCanConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);
        boolean callerCanDecideAll = currentUser.has(Permissions.LEAVE_DECIDE_ALL);
        LocalDate today = LocalDate.ofInstant(clock.instant(), WorkScheduleService.CAMPUS_ZONE);

        List<LeaveRequestResponse> out = new ArrayList<>(rows.size());
        for (LeaveRequestRow r : rows) {
            EmployeeRef emp = emps.get(r.employeeId());
            EmployeeSummary sum = emp == null ? new EmployeeSummary(r.employeeId(), "", "", null, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(),
                            emp.departmentId() == null ? null : deptNames.get(emp.departmentId()), emp.positionTitle());
            boolean isSelf = currentUser.isSelf(r.employeeId());
            boolean hideConfidential = r.confidential() && !isSelf && !callerCanConf;

            Ref typeRef = hideConfidential ? null : new Ref(r.leaveTypeId(), r.leaveTypeName());
            String privReason = (isSelf || callerCanConf) ? r.privateReason() : null;

            DecisionRoute route = decisionRouter.route(r.employeeId(), r.confidential());
            boolean canDecide = r.state() == LeaveState.PENDING && !isSelf && (
                    (!r.confidential() && route.target() == RouteTarget.SUPERVISOR
                            && callerEmpId != null && callerEmpId.equals(route.supervisorEmployeeId()))
                    || (!r.confidential() && callerCanDecideAll)
                    || (r.confidential() && callerCanConf && callerCanDecideAll));
            boolean canWithdraw = isSelf && r.state() == LeaveState.PENDING;
            CancellationResponse cancel = latestCancels.get(r.id());
            boolean hasPendingCancel = cancel != null && cancel.state() == CancellationState.PENDING;
            boolean canRequestCancel = isSelf && r.state() == LeaveState.APPROVED
                    && today.isBefore(r.startDate()) && !hasPendingCancel;

            Decision decision = r.decidedBy() == null ? null
                    : new Decision(new Ref(r.decidedBy(), userNames.getOrDefault(r.decidedBy(), "Reviewer")),
                            r.decidedAt(), r.decisionReason());

            BigDecimal currentQty = null;
            Boolean balanceSufficient = null;
            List<TeamLeaveOverlap> teamLeave = null;
            if (includeDetail) {
                LeaveTypeRow lt = findTypeOrThrow(r.leaveTypeId());
                Calculation calc = calculate(r.employeeId(), lt, r.startDate(), r.endDate(), r.dayPart());
                currentQty = calc.quantity();
                if (lt.balanceTracked()) {
                    BigDecimal bal = currentBalance(r.employeeId(), lt.id(), r.startDate().getYear());
                    balanceSufficient = bal.compareTo(currentQty) >= 0;
                } else {
                    balanceSufficient = true;
                }
                teamLeave = findTeamLeaveOverlaps(r.employeeId(), r.startDate(), r.endDate());
            }

            out.add(new LeaveRequestResponse(
                    r.id(), sum, typeRef, r.confidential(), r.startDate(), r.endDate(), r.dayPart(),
                    scale2(r.quantity()), hideConfidential ? null : r.approverNote(), privReason,
                    r.state(), decision, cancel, r.submittedAt(), route.target(), route.reason(),
                    canDecide, canWithdraw, canRequestCancel, currentQty, balanceSufficient, teamLeave, r.version()));
        }
        return out;
    }

    private List<TeamLeaveOverlap> findTeamLeaveOverlaps(UUID employeeId, LocalDate from, LocalDate to) {
        Optional<UUID> sup = reportingLines.currentSupervisor(employeeId);
        if (sup.isEmpty()) return List.of();
        Set<UUID> peers = new HashSet<>(reportingLines.currentDirectReports(sup.get()));
        peers.remove(employeeId);
        if (peers.isEmpty()) return List.of();
        return jdbc.sql("""
                select e.full_name, r.start_date, r.end_date
                from leave_requests r
                join employees e on e.id = r.employee_id
                where r.employee_id in (:peers)
                  and r.state = 'APPROVED'
                  and r.start_date <= :to and r.end_date >= :from
                order by r.start_date asc
                """)
                .param("peers", peers)
                .param("from", from)
                .param("to", to)
                .query((rs, i) -> new TeamLeaveOverlap(
                        rs.getString("full_name"),
                        rs.getDate("start_date").toLocalDate(),
                        rs.getDate("end_date").toLocalDate()))
                .list();
    }

    private List<CancellationResponse> toCancellationResponses(List<CancellationRow> rows) {
        if (rows.isEmpty()) return List.of();
        Set<UUID> empIds = rows.stream().map(CancellationRow::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(empIds);
        Map<UUID, String> userNames = loadUserNames(rows.stream()
                .map(CancellationRow::decidedBy).filter(Objects::nonNull).collect(Collectors.toSet()));
        UUID callerEmpId = currentUser.get().employeeId();
        boolean callerCanConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);
        boolean callerCanDecideAll = currentUser.has(Permissions.LEAVE_DECIDE_ALL);

        List<CancellationResponse> out = new ArrayList<>(rows.size());
        for (CancellationRow c : rows) {
            EmployeeRef emp = emps.get(c.employeeId());
            EmployeeSummary sum = emp == null ? new EmployeeSummary(c.employeeId(), "", "", null, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), null, emp.positionTitle());
            DecisionRoute route = decisionRouter.route(c.employeeId(), c.confidential());
            boolean notSelf = !currentUser.isSelf(c.employeeId());
            boolean canDecide = c.state() == CancellationState.PENDING && notSelf && (
                    (!c.confidential() && route.target() == RouteTarget.SUPERVISOR
                            && callerEmpId != null && callerEmpId.equals(route.supervisorEmployeeId()))
                    || (!c.confidential() && callerCanDecideAll)
                    || (c.confidential() && callerCanConf && callerCanDecideAll));
            Decision dec = c.decidedBy() == null ? null
                    : new Decision(new Ref(c.decidedBy(), userNames.getOrDefault(c.decidedBy(), "Reviewer")),
                            c.decidedAt(), c.decisionReason());
            out.add(new CancellationResponse(c.id(), c.leaveRequestId(), sum, c.startDate(), c.endDate(),
                    scale2(c.quantity()), c.direct(), c.reason(), c.state(), dec, canDecide,
                    route.target(), c.createdAt()));
        }
        return out;
    }

    private void notifyRequester(UUID employeeId, String eventKey, NotificationType type, String title, String body,
            String linkPath) {
        userAccounts.findByEmployeeId(employeeId).ifPresent(user ->
                notificationSender.send(new NotificationCommand(eventKey, type, Set.of(user.id()), title, body, linkPath)));
    }

    private LeaveTypeResponse getType(UUID id) {
        LeaveTypeRow r = findTypeOrThrow(id);
        boolean inUse = jdbc.sql("select exists(select 1 from leave_requests where leave_type_id = :id)")
                .param("id", id).query(Boolean.class).single();
        return new LeaveTypeResponse(r.id(), r.code(), r.name(), r.balanceTracked(), r.confidential(),
                r.status(), inUse, r.version());
    }

    private LeaveTypeRow findTypeOrThrow(UUID id) {
        return jdbc.sql("select id, code, name, balance_tracked, confidential, status, version from leave_types where id = :id")
                .param("id", id).query(this::mapType).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private LeaveRequestRow findRequestOrThrow(UUID id) {
        return jdbc.sql(REQ_SELECT + " where r.id = :id").param("id", id)
                .query(this::mapRequest).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private CancellationRow findCancellationOrThrow(UUID id) {
        return jdbc.sql(CANCEL_SELECT + " where c.id = :id").param("id", id)
                .query(this::mapCancellation).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private Map<UUID, String> loadDepartmentNames(Set<UUID> deptIds) {
        if (deptIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select id, name from departments where id in (:ids)").param("ids", deptIds)
                .query((rs, i) -> { map.put(rs.getObject("id", UUID.class), rs.getString("name")); return null; }).list();
        return map;
    }

    private Map<UUID, String> loadUserNames(Set<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select u.id, coalesce(e.full_name, u.username) as display_name from users u left join employees e on e.id = u.employee_id where u.id in (:ids)")
                .param("ids", userIds)
                .query((rs, i) -> { map.put(rs.getObject("id", UUID.class), rs.getString("display_name")); return null; }).list();
        return map;
    }

    private static BigDecimal scale2(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static final String REQ_SELECT = """
            select r.id, r.employee_id, r.leave_type_id, lt.name as leave_type_name, lt.confidential,
                   r.start_date, r.end_date, r.day_part, r.quantity, r.approver_note, r.private_reason,
                   r.state, r.decided_by, r.decided_at, r.decision_reason, r.submitted_at, r.version
            from leave_requests r
            join leave_types lt on lt.id = r.leave_type_id
            """;

    private static final String CANCEL_SELECT = """
            select c.id, c.leave_request_id, r.employee_id, lt.confidential, r.start_date, r.end_date, r.quantity,
                   c.direct, c.reason, c.state, c.decided_by, c.decided_at, c.decision_reason, c.created_at
            from leave_cancellations c
            join leave_requests r on r.id = c.leave_request_id
            join leave_types lt on lt.id = r.leave_type_id
            """;

    private LeaveTypeRow mapType(ResultSet rs, int rowNum) throws SQLException {
        return new LeaveTypeRow(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("name"),
                rs.getBoolean("balance_tracked"), rs.getBoolean("confidential"),
                LeaveTypeStatus.valueOf(rs.getString("status")), rs.getLong("version"));
    }

    private LeaveRequestRow mapRequest(ResultSet rs, int rowNum) throws SQLException {
        return new LeaveRequestRow(
                rs.getObject("id", UUID.class), rs.getObject("employee_id", UUID.class),
                rs.getObject("leave_type_id", UUID.class), rs.getString("leave_type_name"),
                rs.getBoolean("confidential"),
                rs.getDate("start_date").toLocalDate(), rs.getDate("end_date").toLocalDate(),
                DayPart.valueOf(rs.getString("day_part")), rs.getBigDecimal("quantity"),
                rs.getString("approver_note"), rs.getString("private_reason"),
                LeaveState.valueOf(rs.getString("state")),
                rs.getObject("decided_by", UUID.class),
                rs.getTimestamp("decided_at") == null ? null : rs.getTimestamp("decided_at").toInstant(),
                rs.getString("decision_reason"),
                rs.getTimestamp("submitted_at").toInstant(), rs.getLong("version"));
    }

    private CancellationRow mapCancellation(ResultSet rs, int rowNum) throws SQLException {
        return new CancellationRow(
                rs.getObject("id", UUID.class), rs.getObject("leave_request_id", UUID.class),
                rs.getObject("employee_id", UUID.class), rs.getBoolean("confidential"),
                rs.getDate("start_date").toLocalDate(), rs.getDate("end_date").toLocalDate(),
                rs.getBigDecimal("quantity"), rs.getBoolean("direct"), rs.getString("reason"),
                CancellationState.valueOf(rs.getString("state")),
                rs.getObject("decided_by", UUID.class),
                rs.getTimestamp("decided_at") == null ? null : rs.getTimestamp("decided_at").toInstant(),
                rs.getString("decision_reason"), rs.getTimestamp("created_at").toInstant());
    }

    private record EmpDateKey(UUID employeeId, LocalDate date) {}
    private record LeaveTypeRow(UUID id, String code, String name, boolean balanceTracked, boolean confidential,
            LeaveTypeStatus status, long version) {}
    private record LeaveRequestRow(UUID id, UUID employeeId, UUID leaveTypeId, String leaveTypeName,
            boolean confidential, LocalDate startDate, LocalDate endDate, DayPart dayPart, BigDecimal quantity,
            String approverNote, String privateReason, LeaveState state, UUID decidedBy, Instant decidedAt,
            String decisionReason, Instant submittedAt, long version) {}
    private record CancellationRow(UUID id, UUID leaveRequestId, UUID employeeId, boolean confidential,
            LocalDate startDate, LocalDate endDate, BigDecimal quantity, boolean direct, String reason,
            CancellationState state, UUID decidedBy, Instant decidedAt, String decisionReason, Instant createdAt) {}
    private record Calculation(BigDecimal quantity, List<LeavePreviewDay> days, List<String> problems) {}
}
