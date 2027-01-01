package com.kit.hrms.modules.selfservice.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.common.workflow.DecisionSource;
import com.kit.hrms.common.workflow.DecisionType;
import com.kit.hrms.common.workflow.PendingDecisionRef;
import com.kit.hrms.modules.attendance.api.AttendanceDayRef;
import com.kit.hrms.modules.attendance.api.AttendanceDays;
import com.kit.hrms.modules.attendance.api.DayFlag;
import com.kit.hrms.modules.attendance.api.DayStatus;
import com.kit.hrms.modules.attendance.service.WorkScheduleService;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.document.api.Classification;
import com.kit.hrms.modules.document.api.DocumentCategory;
import com.kit.hrms.modules.document.api.DocumentContent;
import com.kit.hrms.modules.document.api.DocumentRef;
import com.kit.hrms.modules.document.api.DocumentStore;
import com.kit.hrms.modules.document.api.StoreDocumentCommand;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.leave.api.ApprovedLeave;
import com.kit.hrms.modules.leave.api.LeavePeriodRef;
import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import com.kit.hrms.modules.notification.api.NotificationType;
import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.CompleteHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.CreateHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.HrRequestCategory;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.HrRequestResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.HrRequestState;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.MyProfileResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.PendingDecisionResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.RejectHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TakeHrRequest;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TeamLeaveEntry;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TeamMemberResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TeamSummaryResponse;
import com.kit.hrms.modules.selfservice.dto.SelfServiceDtos.TeamTodayStatus;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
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
import org.springframework.web.multipart.MultipartFile;

@Service
public class SelfServiceService {

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final ReportingLines reportingLines;
    private final AttendanceDays attendanceDays;
    private final ApprovedLeave approvedLeave;
    private final DocumentStore documentStore;
    private final List<DecisionSource> decisionSources;
    private final UserAccounts userAccounts;
    private final NotificationSender notificationSender;
    private final ExternalIds externalIds;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;

    public SelfServiceService(JdbcClient jdbc, EmployeeLookup employeeLookup, ReportingLines reportingLines,
            AttendanceDays attendanceDays, ApprovedLeave approvedLeave, DocumentStore documentStore,
            List<DecisionSource> decisionSources, UserAccounts userAccounts, NotificationSender notificationSender,
            ExternalIds externalIds, AccessScope accessScope, CurrentUser currentUser, AuditRecorder audit,
            Clock clock) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.reportingLines = reportingLines;
        this.attendanceDays = attendanceDays;
        this.approvedLeave = approvedLeave;
        this.documentStore = documentStore;
        this.decisionSources = decisionSources;
        this.userAccounts = userAccounts;
        this.notificationSender = notificationSender;
        this.externalIds = externalIds;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    // ---- Own profile (FR-HRMS-12-01) ----

    @Transactional(readOnly = true)
    public MyProfileResponse myProfile() {
        UUID empId = currentUser.employeeId();
        return jdbc.sql("""
                select e.id, e.staff_no, e.full_name, e.work_email, e.status, e.status_effective_date,
                       e.department_id, d.name as department_name,
                       e.position_id, p.title as position_title,
                       ep.private_contact
                from employees e
                left join departments d on d.id = e.department_id
                left join positions p on p.id = e.position_id
                left join employee_private_profiles ep on ep.employee_id = e.id
                where e.id = :id
                """)
                .param("id", empId)
                .query((rs, i) -> {
                    UUID deptId = rs.getObject("department_id", UUID.class);
                    UUID posId = rs.getObject("position_id", UUID.class);
                    Ref dept = deptId == null ? null : new Ref(deptId, rs.getString("department_name"));
                    Ref pos = posId == null ? null : new Ref(posId, rs.getString("position_title"));
                    Ref sup = reportingLines.currentSupervisor(empId)
                            .map(supId -> {
                                EmployeeRef s = employeeLookup.get(supId);
                                return new Ref(s.id(), s.fullName());
                            })
                            .orElse(null);
                    return new MyProfileResponse(
                            rs.getObject("id", UUID.class),
                            rs.getString("staff_no"),
                            rs.getString("full_name"),
                            rs.getString("work_email"),
                            rs.getString("status"),
                            rs.getDate("status_effective_date") == null ? null
                                    : rs.getDate("status_effective_date").toLocalDate(),
                            dept, pos, sup,
                            rs.getString("private_contact"));
                })
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    // ---- Own HR requests ----

    @Transactional(readOnly = true)
    public PagedResponse<HrRequestResponse> myHrRequests(List<HrRequestState> states, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        UUID empId = currentUser.employeeId();
        StringBuilder where = new StringBuilder(" where r.employee_id = :empId");
        Map<String, Object> params = new HashMap<>();
        params.put("empId", empId);
        if (states != null && !states.isEmpty()) {
            where.append(" and r.state in (:states)");
            params.put("states", states.stream().map(Enum::name).toList());
        }
        var countQ = jdbc.sql("select count(*) from hr_requests r" + where);
        var listQ = jdbc.sql(REQ_SELECT + where + " order by r.created_at desc, r.id desc limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<HrRequestRow> rows = listQ.param("limit", safeSize).param("offset", safePage * safeSize)
                .query(this::mapRow).list();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(toResponses(rows, true),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional
    public HrRequestResponse submitHrRequest(CreateHrRequest request) {
        UUID empId = currentUser.employeeId();
        Optional<HrRequestRow> existing = jdbc.sql(REQ_SELECT
                        + " where r.employee_id = :empId and r.request_key = :key")
                .param("empId", empId)
                .param("key", request.requestKey())
                .query(this::mapRow)
                .optional();
        if (existing.isPresent()) {
            return toResponses(List.of(existing.get()), true).getFirst();
        }

        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into hr_requests (id, external_id, request_key, employee_id, category, subject, details,
                    state, created_at, updated_at, version)
                values (:id, :extId, :key, :empId, :cat, :subject, :details, 'SUBMITTED', :now, :now, 0)
                """)
                .param("id", id)
                .param("extId", externalIds.next(ExternalIdType.HR_REQUEST))
                .param("key", request.requestKey())
                .param("empId", empId)
                .param("cat", request.category().name())
                .param("subject", request.subject().strip())
                .param("details", request.details().strip())
                .param("now", Timestamp.from(now))
                .update();

        audit.record(AuditEntry.business("selfservice.hr-request.submit", "HrRequest", id, empId,
                new FieldChange("category", null, request.category().name())));
        return toResponses(List.of(findOrThrow(id)), true).getFirst();
    }

    @Transactional
    public HrRequestResponse withdrawHrRequest(UUID id) {
        UUID empId = currentUser.employeeId();
        HrRequestRow row = lockOrThrow(id);
        if (!row.employeeId().equals(empId)) {
            throw new ResourceNotFoundException();
        }
        if (row.state() != HrRequestState.SUBMITTED && row.state() != HrRequestState.IN_REVIEW) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This HR request is already closed.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update hr_requests
                set state = 'WITHDRAWN', closed_at = :now, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
        audit.record(AuditEntry.business("selfservice.hr-request.withdraw", "HrRequest", id, empId,
                new FieldChange("state", row.state().name(), "WITHDRAWN")));
        return toResponses(List.of(findOrThrow(id)), true).getFirst();
    }

    @Transactional
    public DocumentContent downloadResponseFile(UUID id) {
        UUID empId = currentUser.employeeId();
        HrRequestRow row = findOrThrow(id);
        if (!row.employeeId().equals(empId) || row.documentId() == null) {
            throw new ResourceNotFoundException();
        }
        return documentStore.open(row.documentId());
    }

    // ---- HR Queue ----

    @Transactional(readOnly = true)
    public PagedResponse<HrRequestResponse> listHrRequests(List<HrRequestState> states, HrRequestCategory category,
            UUID departmentId, UUID employeeId, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (states != null && !states.isEmpty()) {
            where.append(" and r.state in (:states)");
            params.put("states", states.stream().map(Enum::name).toList());
        }
        if (category != null) {
            where.append(" and r.category = :cat");
            params.put("cat", category.name());
        }
        if (employeeId != null) {
            where.append(" and r.employee_id = :empId");
            params.put("empId", employeeId);
        }
        if (departmentId != null) {
            where.append(" and exists(select 1 from employees e where e.id = r.employee_id and e.department_id = :deptId)");
            params.put("deptId", departmentId);
        }
        String orderBy = "createdAt,asc".equals(sort)
                ? " order by r.created_at asc, r.id asc"
                : " order by r.created_at desc, r.id desc";

        var countQ = jdbc.sql("select count(*) from hr_requests r" + where);
        var listQ = jdbc.sql(REQ_SELECT + where + orderBy + " limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<HrRequestRow> rows = listQ.param("limit", safeSize).param("offset", safePage * safeSize)
                .query(this::mapRow).list();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(toResponses(rows, false),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public HrRequestResponse getHrRequest(UUID id) {
        return toResponses(List.of(findOrThrow(id)), false).getFirst();
    }

    @Transactional
    public HrRequestResponse take(UUID id, TakeHrRequest request) {
        HrRequestRow row = lockOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        UUID actorId = currentUser.userId();
        Instant now = clock.instant();

        if (row.state() == HrRequestState.SUBMITTED) {
            jdbc.sql("""
                    update hr_requests
                    set state = 'IN_REVIEW', assigned_to = :actor, review_started_at = :now,
                        updated_at = :now, version = version + 1
                    where id = :id
                    """)
                    .param("actor", actorId)
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();

            audit.record(AuditEntry.business("selfservice.hr-request.take", "HrRequest", id, row.employeeId(),
                    new FieldChange("state", "SUBMITTED", "IN_REVIEW")));

            notifyRequester(row.employeeId(), "hrrequest.review:" + id, NotificationType.HR_REQUEST_IN_REVIEW,
                    "HR request in review", "Your HR request is now being reviewed.", "/me/requests");
            return toResponses(List.of(findOrThrow(id)), false).getFirst();
        }

        if (row.state() == HrRequestState.IN_REVIEW) {
            if (actorId.equals(row.assignedTo())) {
                return toResponses(List.of(row), false).getFirst();
            }
            String reason = request == null ? null : request.reason();
            if (reason == null || reason.isBlank()) {
                String ownerName = loadUserNames(Set.of(row.assignedTo())).getOrDefault(row.assignedTo(), "another officer");
                throw new AppException(SelfServiceErrorCode.REQUEST_ALREADY_TAKEN,
                        "This request was already taken by " + ownerName + ".");
            }
            jdbc.sql("""
                    update hr_requests
                    set assigned_to = :actor, takeover_reason = :reason, updated_at = :now, version = version + 1
                    where id = :id
                    """)
                    .param("actor", actorId)
                    .param("reason", reason.strip())
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
            audit.record(AuditEntry.business("selfservice.hr-request.takeover", "HrRequest", id, row.employeeId(),
                    new FieldChange("assignedTo", row.assignedTo().toString(), actorId.toString())));
            return toResponses(List.of(findOrThrow(id)), false).getFirst();
        }

        throw new AppException(CommonErrorCode.INVALID_STATE, "This HR request cannot be taken in its current state.");
    }

    @Transactional
    public HrRequestResponse complete(UUID id, CompleteHrRequest request, MultipartFile file) {
        HrRequestRow row = lockOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (row.state() != HrRequestState.IN_REVIEW) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only an in-review request can be completed.");
        }
        if (!currentUser.userId().equals(row.assignedTo())) {
            throw new AppException(SelfServiceErrorCode.NOT_ASSIGNED);
        }
        String text = request == null || request.responseText() == null ? null : request.responseText().strip();
        boolean hasText = text != null && !text.isEmpty();
        boolean hasFile = file != null && !file.isEmpty();
        if (!hasText && !hasFile) {
            throw new AppException(SelfServiceErrorCode.RESPONSE_REQUIRED);
        }

        UUID docId = null;
        if (hasFile) {
            DocumentRef stored = documentStore.store(new StoreDocumentCommand(
                    row.employeeId(),
                    "HR response: " + row.subject(),
                    DocumentCategory.HR_RESPONSE,
                    Classification.STANDARD,
                    true,
                    file));
            docId = stored.id();
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update hr_requests
                set state = 'COMPLETED', response_text = :text, document_id = :docId,
                    closed_at = :now, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("text", hasText ? text : null)
                .param("docId", docId)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("selfservice.hr-request.complete", "HrRequest", id, row.employeeId(),
                new FieldChange("state", "IN_REVIEW", "COMPLETED")));

        notifyRequester(row.employeeId(), "hrrequest.decided:" + id, NotificationType.HR_REQUEST_DECIDED,
                "HR request completed", "Your HR request was completed.", "/me/requests");

        return toResponses(List.of(findOrThrow(id)), false).getFirst();
    }

    @Transactional
    public HrRequestResponse reject(UUID id, RejectHrRequest request) {
        HrRequestRow row = lockOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (row.state() != HrRequestState.IN_REVIEW) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only an in-review request can be rejected.");
        }
        if (!currentUser.userId().equals(row.assignedTo())) {
            throw new AppException(SelfServiceErrorCode.NOT_ASSIGNED);
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update hr_requests
                set state = 'REJECTED', decision_reason = :reason, closed_at = :now,
                    updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("reason", request.reason().strip())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("selfservice.hr-request.reject", "HrRequest", id, row.employeeId(),
                new FieldChange("state", "IN_REVIEW", "REJECTED")));

        notifyRequester(row.employeeId(), "hrrequest.decided:" + id, NotificationType.HR_REQUEST_DECIDED,
                "HR request decided", "Your HR request was decided.", "/me/requests");

        return toResponses(List.of(findOrThrow(id)), false).getFirst();
    }

    // ---- Supervisor team & decisions ----

    @Transactional(readOnly = true)
    public List<TeamMemberResponse> team() {
        UUID supEmpId = currentUser.employeeId();
        Set<UUID> reports = reportingLines.currentDirectReports(supEmpId);
        if (reports.isEmpty()) return List.of();

        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(reports);
        Map<UUID, String> deptNames = loadDepartmentNames(emps.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));
        LocalDate today = LocalDate.ofInstant(clock.instant(), WorkScheduleService.CAMPUS_ZONE);
        Map<UUID, AttendanceDayRef> todayMap = attendanceDays.days(reports, today, today).stream()
                .collect(Collectors.toMap(AttendanceDayRef::employeeId, d -> d, (a, b) -> a));

        return reports.stream()
                .map(emps::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(EmployeeRef::fullName))
                .map(e -> {
                    EmployeeSummary sum = new EmployeeSummary(e.id(), e.staffNo(), e.fullName(),
                            e.departmentId() == null ? null : deptNames.get(e.departmentId()), e.positionTitle());
                    AttendanceDayRef d = todayMap.get(e.id());
                    TeamTodayStatus ts = d == null ? null : new TeamTodayStatus(d.status(), d.flags());
                    return new TeamMemberResponse(sum, e.status() == null ? null : e.status().name(), ts);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TeamSummaryResponse> teamSummary(LocalDate from, LocalDate to) {
        WorkScheduleService.validateRange(from, to);
        UUID supEmpId = currentUser.employeeId();
        Set<UUID> reports = reportingLines.currentDirectReports(supEmpId);
        if (reports.isEmpty()) return List.of();

        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(reports);
        Map<UUID, String> deptNames = loadDepartmentNames(emps.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));

        Map<UUID, List<AttendanceDayRef>> daysByEmp = attendanceDays.days(reports, from, to).stream()
                .collect(Collectors.groupingBy(AttendanceDayRef::employeeId));
        Map<UUID, List<LeavePeriodRef>> leaveByEmp = approvedLeave.periods(reports, from, to).stream()
                .collect(Collectors.groupingBy(LeavePeriodRef::employeeId));

        return reports.stream()
                .map(emps::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(EmployeeRef::fullName))
                .map(e -> {
                    EmployeeSummary sum = new EmployeeSummary(e.id(), e.staffNo(), e.fullName(),
                            e.departmentId() == null ? null : deptNames.get(e.departmentId()), e.positionTitle());
                    List<AttendanceDayRef> empDays = daysByEmp.getOrDefault(e.id(), List.of());
                    Map<DayStatus, Integer> byStatus = new EnumMap<>(DayStatus.class);
                    int scheduled = 0;
                    int late = 0;
                    int workMin = 0;
                    for (AttendanceDayRef d : empDays) {
                        byStatus.merge(d.status(), 1, Integer::sum);
                        if (d.status() != DayStatus.NON_WORKING) scheduled++;
                        if (d.flags().contains(DayFlag.LATE)) late++;
                        if (d.workMinutes() != null) workMin += d.workMinutes();
                    }
                    List<TeamLeaveEntry> leaves = leaveByEmp.getOrDefault(e.id(), List.of()).stream()
                            .map(l -> new TeamLeaveEntry(l.startDate(), l.endDate(), l.quantity(), l.leaveTypeName()))
                            .toList();
                    return new TeamSummaryResponse(sum, scheduled, byStatus, late, workMin, leaves);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PendingDecisionResponse> decisions(DecisionType type) {
        UUID callerEmpId = currentUser.get().employeeId();
        boolean callerIsHr = currentUser.has(Permissions.LEAVE_DECIDE_ALL)
                || currentUser.has(Permissions.ATTENDANCE_CORRECT);
        boolean callerCanConf = currentUser.has(Permissions.LEAVE_CONFIDENTIAL);

        List<PendingDecisionRef> raw = new ArrayList<>();
        for (DecisionSource source : decisionSources) {
            for (PendingDecisionRef ref : source.pendingFor(callerEmpId, callerIsHr, callerCanConf)) {
                if (callerEmpId != null && callerEmpId.equals(ref.employeeId())) {
                    continue; // Never own items (Rule 4)
                }
                if (type != null && ref.type() != type) {
                    continue;
                }
                raw.add(ref);
            }
        }
        raw.sort(Comparator.comparing(PendingDecisionRef::submittedAt));

        Set<UUID> empIds = raw.stream().map(PendingDecisionRef::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = loadDepartmentNames(emps.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));

        return raw.stream().map(r -> {
            EmployeeRef e = emps.get(r.employeeId());
            EmployeeSummary sum = e == null ? new EmployeeSummary(r.employeeId(), "", "", null, null)
                    : new EmployeeSummary(e.id(), e.staffNo(), e.fullName(),
                            e.departmentId() == null ? null : deptNames.get(e.departmentId()), e.positionTitle());
            return new PendingDecisionResponse(r.type(), r.id(), sum, r.from(), r.to(),
                    r.submittedAt(), r.routedTo(), r.routeReason());
        }).toList();
    }

    // ---- Helpers ----

    private void notifyRequester(UUID employeeId, String eventKey, NotificationType type, String title, String body,
            String linkPath) {
        userAccounts.findByEmployeeId(employeeId).ifPresent(user ->
                notificationSender.send(new NotificationCommand(eventKey, type, Set.of(user.id()), title, body, linkPath)));
    }

    private HrRequestRow findOrThrow(UUID id) {
        return jdbc.sql(REQ_SELECT + " where r.id = :id").param("id", id)
                .query(this::mapRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private HrRequestRow lockOrThrow(UUID id) {
        return jdbc.sql(REQ_SELECT + " where r.id = :id for update").param("id", id)
                .query(this::mapRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private List<HrRequestResponse> toResponses(List<HrRequestRow> rows, boolean forRequester) {
        if (rows.isEmpty()) return List.of();
        Set<UUID> empIds = rows.stream().map(HrRequestRow::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = loadDepartmentNames(emps.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<UUID, String> userNames = forRequester ? Map.of() : loadUserNames(rows.stream()
                .map(HrRequestRow::assignedTo).filter(Objects::nonNull).collect(Collectors.toSet()));

        List<HrRequestResponse> out = new ArrayList<>(rows.size());
        for (HrRequestRow r : rows) {
            EmployeeRef e = emps.get(r.employeeId());
            EmployeeSummary sum = e == null ? new EmployeeSummary(r.employeeId(), "", "", null, null)
                    : new EmployeeSummary(e.id(), e.staffNo(), e.fullName(),
                            e.departmentId() == null ? null : deptNames.get(e.departmentId()), e.positionTitle());
            Ref assigned = (forRequester || r.assignedTo() == null) ? null
                    : new Ref(r.assignedTo(), userNames.getOrDefault(r.assignedTo(), "HR officer"));
            FileInfo file = null;
            if (r.documentId() != null) {
                DocumentRef d = documentStore.get(r.documentId());
                file = new FileInfo(d.id(), d.fileName(), d.contentType(), d.sizeBytes(), d.uploadedAt());
            }
            out.add(new HrRequestResponse(r.id(), sum, r.category(), r.subject(), r.details(), r.state(),
                    assigned, r.responseText(), file, r.decisionReason(),
                    r.createdAt(), r.reviewStartedAt(), r.closedAt()));
        }
        return out;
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

    private static final String REQ_SELECT = """
            select r.id, r.employee_id, r.category, r.subject, r.details, r.state, r.assigned_to,
                   r.response_text, r.document_id, r.decision_reason, r.created_at, r.review_started_at, r.closed_at
            from hr_requests r
            """;

    private HrRequestRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new HrRequestRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                HrRequestCategory.valueOf(rs.getString("category")),
                rs.getString("subject"),
                rs.getString("details"),
                HrRequestState.valueOf(rs.getString("state")),
                rs.getObject("assigned_to", UUID.class),
                rs.getString("response_text"),
                rs.getObject("document_id", UUID.class),
                rs.getString("decision_reason"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("review_started_at") == null ? null : rs.getTimestamp("review_started_at").toInstant(),
                rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toInstant());
    }

    private record HrRequestRow(UUID id, UUID employeeId, HrRequestCategory category, String subject, String details,
            HrRequestState state, UUID assignedTo, String responseText, UUID documentId, String decisionReason,
            Instant createdAt, Instant reviewStartedAt, Instant closedAt) {}
}
