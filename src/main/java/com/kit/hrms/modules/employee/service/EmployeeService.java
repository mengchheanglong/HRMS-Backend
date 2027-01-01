package com.kit.hrms.modules.employee.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FieldErrorDetail;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.modules.employee.dto.CreateEmployeeRequest;
import com.kit.hrms.modules.employee.dto.DuplicateCheckRequest;
import com.kit.hrms.modules.employee.dto.DuplicateCheckRequest.DuplicateCheckResponse;
import com.kit.hrms.modules.employee.dto.DuplicateCheckRequest.Match;
import com.kit.hrms.modules.employee.dto.EmployeeResponse;
import com.kit.hrms.modules.employee.dto.HistoryEntry;
import com.kit.hrms.modules.employee.dto.PrivateProfileDto;
import com.kit.hrms.modules.employee.dto.UpdateEmployeeRequest;
import com.kit.hrms.modules.employee.entity.EmployeeErrorCode;
import com.kit.hrms.modules.leave.api.AvailabilitySharing;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Employee information, duplicate check, restricted private profile, and history (HRMS01). */
@Service
public class EmployeeService {

    private final JdbcClient jdbc;
    private final OrganizationLookup orgLookup;
    private final ReportingLines reportingLines;
    private final UserAccounts userAccounts;
    private final ObjectProvider<AvailabilitySharing> availabilitySharing;
    private final AuditRecorder audit;
    private final CurrentUser currentUser;
    private final AccessScope accessScope;
    private final ExternalIds externalIds;
    private final Clock clock;

    public EmployeeService(
            JdbcClient jdbc,
            OrganizationLookup orgLookup,
            ReportingLines reportingLines,
            UserAccounts userAccounts,
            ObjectProvider<AvailabilitySharing> availabilitySharing,
            AuditRecorder audit,
            CurrentUser currentUser,
            AccessScope accessScope,
            ExternalIds externalIds,
            Clock clock) {
        this.jdbc = jdbc;
        this.orgLookup = orgLookup;
        this.reportingLines = reportingLines;
        this.userAccounts = userAccounts;
        this.availabilitySharing = availabilitySharing;
        this.audit = audit;
        this.currentUser = currentUser;
        this.accessScope = accessScope;
        this.externalIds = externalIds;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PagedResponse<EmployeeResponse> list(String q, UUID departmentId, EmployeeStatus status,
            RecordState recordState, Pageable pageable) {
        String search = (q != null && !q.isBlank()) ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%" : null;
        String where = """
                where (cast(:q as varchar) is null or lower(e.full_name) like :q or lower(e.staff_no) like :q)
                  and (cast(:deptId as uuid) is null or e.department_id = :deptId)
                  and (cast(:status as varchar) is null or e.status = :status)
                  and (cast(:state as varchar) is null or e.record_state = :state)
                """;

        long total = jdbc.sql("select count(*) from employees e " + where)
                .param("q", search)
                .param("deptId", departmentId)
                .param("status", status == null ? null : status.name())
                .param("state", recordState == null ? null : recordState.name())
                .query(Long.class).single();

        String orderBy = resolveOrderBy(pageable.getSort());
        List<EmpRow> rows = jdbc.sql("""
                select e.id, e.external_id, e.staff_no, e.full_name, e.work_email, e.record_state,
                       e.status, e.status_effective_date, e.department_id, e.position_id, e.position_title,
                       e.academic_scheduling, e.revision, e.version
                from employees e
                """ + where + " order by " + orderBy + ", e.id asc limit :limit offset :offset")
                .param("q", search)
                .param("deptId", departmentId)
                .param("status", status == null ? null : status.name())
                .param("state", recordState == null ? null : recordState.name())
                .param("limit", pageable.getPageSize())
                .param("offset", pageable.getOffset())
                .query(EmployeeService::mapRow)
                .list();

        boolean canRestricted = currentUser.has(Permissions.EMPLOYEE_RESTRICTED);
        List<EmployeeResponse> items = rows.stream().map(r -> toResponse(r, canRestricted)).toList();
        return PagedResponse.of(new PageImpl<>(items, pageable, total));
    }

    @Transactional(readOnly = true)
    public List<EmployeeSummary> lookup(String q, UUID departmentId, EmployeeStatus status, int size) {
        int limit = Math.max(1, Math.min(size, 50));
        String search = (q != null && !q.isBlank()) ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return jdbc.sql("""
                select e.id, e.staff_no, e.full_name, d.name as dept_name, e.position_title
                from employees e
                left join departments d on d.id = e.department_id
                where e.record_state = 'REGISTERED'
                  and (cast(:q as varchar) is null or lower(e.full_name) like :q or lower(e.staff_no) like :q)
                  and (cast(:deptId as uuid) is null or e.department_id = :deptId)
                  and (cast(:status as varchar) is null or e.status = :status)
                order by e.full_name asc, e.id asc
                limit :limit
                """)
                .param("q", search)
                .param("deptId", departmentId)
                .param("status", status == null ? null : status.name())
                .param("limit", limit)
                .query((rs, i) -> new EmployeeSummary(
                        rs.getObject("id", UUID.class),
                        rs.getString("staff_no"),
                        rs.getString("full_name"),
                        rs.getString("dept_name"),
                        rs.getString("position_title")))
                .list();
    }

    @Transactional(readOnly = true)
    public DuplicateCheckResponse duplicateCheck(DuplicateCheckRequest req, UUID excludeId) {
        String staffNo = blankToNull(req.staffNo());
        String fullName = blankToNull(req.fullName());
        String workEmail = blankToNull(req.workEmail());

        boolean numberTaken = staffNo != null && jdbc.sql("""
                select count(*) from employees
                where lower(staff_no) = lower(:staffNo) and (cast(:exclude as uuid) is null or id <> :exclude)
                """).param("staffNo", staffNo).param("exclude", excludeId).query(Integer.class).single() > 0;

        List<Match> matches = (fullName == null && workEmail == null) ? List.of()
                : jdbc.sql("""
                        select staff_no, full_name, status from employees
                        where record_state <> 'DISCARDED'
                          and (cast(:exclude as uuid) is null or id <> :exclude)
                          and ((cast(:name as varchar) is not null and lower(trim(full_name)) = lower(:name))
                            or (cast(:email as varchar) is not null and lower(trim(coalesce(work_email, ''))) = lower(:email)))
                        order by staff_no asc
                        """)
                        .param("exclude", excludeId)
                        .param("name", fullName)
                        .param("email", workEmail)
                        .query((rs, i) -> new Match(
                                rs.getString("staff_no"),
                                rs.getString("full_name"),
                                rs.getString("status") == null ? null : EmployeeStatus.valueOf(rs.getString("status"))))
                        .list();
        return new DuplicateCheckResponse(numberTaken, matches);
    }

    @Transactional
    public EmployeeResponse createDraft(CreateEmployeeRequest req) {
        String staffNo = req.staffNo().trim();
        String fullName = req.fullName().trim();
        String workEmail = blankToNull(req.workEmail());

        DuplicateCheckResponse dup = duplicateCheck(new DuplicateCheckRequest(staffNo, fullName, workEmail), null);
        if (dup.numberTaken()) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Staff number is already in use.",
                    List.of(new FieldErrorDetail("staffNo", "DUPLICATE", "Staff number is already in use.")));
        }
        if (!dup.matches().isEmpty() && blankToNull(req.duplicateReason()) == null) {
            throw new AppException(EmployeeErrorCode.POSSIBLE_DUPLICATE);
        }

        UUID id = UUID.randomUUID();
        String externalId = externalIds.next(ExternalIdType.EMPLOYEE);
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                insert into employees (id, external_id, staff_no, full_name, work_email, record_state,
                    academic_scheduling, revision, wire_updated_at, created_at, created_by, updated_at, updated_by, version)
                values (:id, :externalId, :staffNo, :fullName, :workEmail, 'DRAFT',
                    false, 1, :now, :now, :actor, :now, :actor, 0)
                """)
                .param("id", id)
                .param("externalId", externalId)
                .param("staffNo", staffNo)
                .param("fullName", fullName)
                .param("workEmail", workEmail)
                .param("now", now)
                .param("actor", currentUser.userId())
                .update();

        jdbc.sql("""
                insert into employee_private_profiles (id, employee_id, created_at, created_by, updated_at, updated_by, version)
                values (:id, :empId, :now, :actor, :now, :actor, 0)
                """).param("id", UUID.randomUUID()).param("empId", id).param("now", now)
                .param("actor", currentUser.userId()).update();

        audit.record(AuditEntry.business("employee.created", "EMPLOYEE", id, id,
                new FieldChange("staffNo", null, staffNo),
                new FieldChange("fullName", null, fullName)));
        return get(id);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse get(UUID id) {
        EmpRow row = findRow(id);
        return toResponse(row, currentUser.has(Permissions.EMPLOYEE_RESTRICTED));
    }

    @Transactional
    public EmployeeResponse update(UUID id, UpdateEmployeeRequest req) {
        accessScope.requireNotSelf(id);
        EmpRow existing = findRow(id);
        if (existing.version() != req.version()) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        if (existing.recordState() == RecordState.DISCARDED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "A discarded draft cannot be edited.");
        }

        String nextFullName = req.fullName().trim();
        String nextEmail = blankToNull(req.workEmail());
        String nextStaffNo = blankToNull(req.staffNo()) != null ? req.staffNo().trim() : existing.staffNo();
        boolean nextScheduling = Boolean.TRUE.equals(req.academicScheduling());

        if (existing.recordState() == RecordState.REGISTERED && !existing.staffNo().equals(nextStaffNo)) {
            throw new AppException(CommonErrorCode.INVALID_STATE,
                    "Staff number cannot be changed after registration.");
        }

        DuplicateCheckResponse dup = duplicateCheck(
                new DuplicateCheckRequest(nextStaffNo, nextFullName, nextEmail), id);
        if (dup.numberTaken()) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Staff number is already in use.",
                    List.of(new FieldErrorDetail("staffNo", "DUPLICATE", "Staff number is already in use.")));
        }
        boolean nameOrEmailChanged = !existing.fullName().equals(nextFullName)
                || !Objects.equals(existing.workEmail(), nextEmail);
        if (nameOrEmailChanged && !dup.matches().isEmpty() && blankToNull(req.duplicateReason()) == null) {
            throw new AppException(EmployeeErrorCode.POSSIBLE_DUPLICATE);
        }

        boolean raiseRevision = existing.recordState() == RecordState.REGISTERED && nameOrEmailChanged;
        long nextRevision = raiseRevision ? existing.revision() + 1L : existing.revision();
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        LocalDate today = LocalDate.now(clock);

        jdbc.sql("""
                update employees
                set full_name = :fullName, work_email = :workEmail, staff_no = :staffNo,
                    academic_scheduling = :sched, revision = :rev,
                    wire_updated_at = case when :raise then :now else wire_updated_at end,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id and version = :version
                """)
                .param("fullName", nextFullName)
                .param("workEmail", nextEmail)
                .param("staffNo", nextStaffNo)
                .param("sched", nextScheduling)
                .param("rev", nextRevision)
                .param("raise", raiseRevision)
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("id", id)
                .param("version", req.version())
                .update();

        List<FieldChange> changes = new ArrayList<>();
        if (!existing.fullName().equals(nextFullName)) {
            recordFieldHistory(id, "fullName", existing.fullName(), nextFullName, today, req.duplicateReason(), nextRevision);
            changes.add(new FieldChange("fullName", existing.fullName(), nextFullName));
        }
        if (!Objects.equals(existing.workEmail(), nextEmail)) {
            recordFieldHistory(id, "workEmail", existing.workEmail(), nextEmail, today, req.duplicateReason(), nextRevision);
            changes.add(new FieldChange("workEmail", existing.workEmail(), nextEmail));
        }
        if (!existing.staffNo().equals(nextStaffNo)) {
            recordFieldHistory(id, "staffNo", existing.staffNo(), nextStaffNo, today, null, nextRevision);
            changes.add(new FieldChange("staffNo", existing.staffNo(), nextStaffNo));
        }
        if (existing.academicScheduling() != nextScheduling) {
            recordFieldHistory(id, "academicScheduling", String.valueOf(existing.academicScheduling()),
                    String.valueOf(nextScheduling), today, null, nextRevision);
            changes.add(new FieldChange("academicScheduling", existing.academicScheduling(), nextScheduling));
            if (nextScheduling) {
                AvailabilitySharing sharing = availabilitySharing.getIfAvailable();
                if (sharing != null) {
                    sharing.shareOpenWindows(id);
                }
            }
        }

        audit.record(AuditEntry.business("employee.updated", "EMPLOYEE", id, id,
                changes.toArray(FieldChange[]::new)));
        return get(id);
    }

    @Transactional
    public EmployeeResponse discard(UUID id, String reason) {
        accessScope.requireNotSelf(id);
        if (reason == null || reason.isBlank()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "A reason is required to discard a draft.");
        }
        EmpRow existing = findRow(id);
        if (existing.recordState() != RecordState.DRAFT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only draft employee records can be discarded.");
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update employees set record_state = 'DISCARDED', updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id
                """).param("now", now).param("actor", currentUser.userId()).param("id", id).update();

        recordFieldHistory(id, "recordState", "DRAFT", "DISCARDED", LocalDate.now(clock), reason.trim(), existing.revision());
        audit.record(AuditEntry.business("employee.discarded", "EMPLOYEE", id, id,
                new FieldChange("recordState", "DRAFT", "DISCARDED")));
        return get(id);
    }

    @Transactional
    public PrivateProfileDto getPrivateProfile(UUID id) {
        findRow(id);
        PrivateProfileDto dto = findOrCreatePrivateProfile(id);
        audit.record(AuditEntry.business("employee.private_profile_viewed", "EMPLOYEE_PRIVATE_PROFILE", id, id));
        return dto;
    }

    @Transactional
    public PrivateProfileDto updatePrivateProfile(UUID id, PrivateProfileDto req) {
        accessScope.requireNotSelf(id);
        EmpRow emp = findRow(id);
        PrivateProfileDto current = findOrCreatePrivateProfile(id);
        if (req.version() == null || !Objects.equals(current.version(), req.version())) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        String contact = blankToNull(req.privateContact());
        String note = blankToNull(req.internalNote());
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                update employee_private_profiles
                set private_contact = :contact, internal_note = :note,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where employee_id = :empId and version = :version
                """)
                .param("contact", contact)
                .param("note", note)
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("empId", id)
                .param("version", req.version())
                .update();

        // Restricted fields record field names only, never values, and leave revision unchanged (Rules 5 & 8)
        List<FieldChange> changes = new ArrayList<>();
        if (!Objects.equals(current.privateContact(), contact)) {
            recordFieldHistory(id, "privateContact", null, null, LocalDate.now(clock), null, emp.revision());
            changes.add(FieldChange.nameOnly("privateContact"));
        }
        if (!Objects.equals(current.internalNote(), note)) {
            recordFieldHistory(id, "internalNote", null, null, LocalDate.now(clock), null, emp.revision());
            changes.add(FieldChange.nameOnly("internalNote"));
        }
        audit.record(AuditEntry.business("employee.private_profile_updated", "EMPLOYEE_PRIVATE_PROFILE", id, id,
                changes.toArray(FieldChange[]::new)));
        return findOrCreatePrivateProfile(id);
    }

    @Transactional(readOnly = true)
    public List<HistoryEntry> history(UUID id) {
        findRow(id);
        List<HistoryEntry> entries = new ArrayList<>();

        // Field history
        entries.addAll(jdbc.sql("""
                select h.effective_date, h.field, h.old_value, h.new_value, h.reason, h.created_at,
                       h.created_by, u.username
                from employee_field_history h left join users u on u.id = h.created_by
                where h.employee_id = :id
                """).param("id", id).query((rs, i) -> {
                    UUID actorId = rs.getObject("created_by", UUID.class);
                    return new HistoryEntry(
                            rs.getDate("effective_date").toLocalDate(),
                            "FIELD",
                            rs.getString("field"),
                            rs.getString("old_value"),
                            rs.getString("new_value"),
                            actorId == null ? null : new Ref(actorId, rs.getString("username")),
                            rs.getString("reason"),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant());
                }).list());

        // Employment status history
        entries.addAll(jdbc.sql("""
                select h.effective_date, h.from_status, h.to_status, h.reason, h.created_at,
                       h.created_by, u.username
                from employment_status_history h left join users u on u.id = h.created_by
                where h.employee_id = :id
                """).param("id", id).query((rs, i) -> {
                    UUID actorId = rs.getObject("created_by", UUID.class);
                    return new HistoryEntry(
                            rs.getDate("effective_date").toLocalDate(),
                            "STATUS",
                            "status",
                            rs.getString("from_status"),
                            rs.getString("to_status"),
                            actorId == null ? null : new Ref(actorId, rs.getString("username")),
                            rs.getString("reason"),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant());
                }).list());

        // Appointments
        entries.addAll(jdbc.sql("""
                select a.start_date, p.title as pos_title, d.name as dept_name, a.state, a.reason,
                       a.created_at, a.created_by, u.username
                from appointments a
                join positions p on p.id = a.position_id
                left join departments d on d.id = a.department_id
                left join users u on u.id = a.created_by
                where a.employee_id = :id
                """).param("id", id).query((rs, i) -> {
                    UUID actorId = rs.getObject("created_by", UUID.class);
                    String desc = rs.getString("pos_title")
                            + (rs.getString("dept_name") != null ? " — " + rs.getString("dept_name") : "")
                            + " (" + rs.getString("state") + ")";
                    return new HistoryEntry(
                            rs.getDate("start_date").toLocalDate(),
                            "APPOINTMENT",
                            "appointment",
                            null,
                            desc,
                            actorId == null ? null : new Ref(actorId, rs.getString("username")),
                            rs.getString("reason"),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant());
                }).list());

        // Reporting lines
        entries.addAll(jdbc.sql("""
                select r.started_on, s.full_name as sup_name, r.ended_on, r.reason, r.created_at,
                       r.created_by, u.username
                from reporting_lines r
                join employees s on s.id = r.supervisor_employee_id
                left join users u on u.id = r.created_by
                where r.employee_id = :id
                """).param("id", id).query((rs, i) -> {
                    UUID actorId = rs.getObject("created_by", UUID.class);
                    String after = rs.getString("sup_name")
                            + (rs.getDate("ended_on") != null ? " (ended " + rs.getDate("ended_on") + ")" : "");
                    return new HistoryEntry(
                            rs.getDate("started_on").toLocalDate(),
                            "REPORTING_LINE",
                            "supervisor",
                            null,
                            after,
                            actorId == null ? null : new Ref(actorId, rs.getString("username")),
                            rs.getString("reason"),
                            rs.getObject("created_at", OffsetDateTime.class).toInstant());
                }).list());

        entries.sort(Comparator.comparing(HistoryEntry::recordedAt).reversed());
        return List.copyOf(entries);
    }

    private void recordFieldHistory(UUID employeeId, String field, String oldValue, String newValue,
            LocalDate effectiveDate, String reason, long revision) {
        jdbc.sql("""
                insert into employee_field_history (id, employee_id, field, old_value, new_value,
                    effective_date, reason, revision, created_at, created_by)
                values (:id, :empId, :field, :oldVal, :newVal, :effDate, :reason, :rev, :now, :actor)
                """)
                .param("id", UUID.randomUUID())
                .param("empId", employeeId)
                .param("field", field)
                .param("oldVal", oldValue)
                .param("newVal", newValue)
                .param("effDate", effectiveDate)
                .param("reason", blankToNull(reason))
                .param("rev", revision)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC))
                .param("actor", currentUser.findUserId().orElse(null))
                .update();
    }

    private PrivateProfileDto findOrCreatePrivateProfile(UUID empId) {
        Optional<PrivateProfileDto> found = jdbc.sql("""
                select private_contact, internal_note, version
                from employee_private_profiles where employee_id = :empId
                """).param("empId", empId)
                .query((rs, i) -> new PrivateProfileDto(
                        rs.getString("private_contact"),
                        rs.getString("internal_note"),
                        rs.getLong("version")))
                .optional();
        if (found.isPresent()) {
            return found.get();
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                insert into employee_private_profiles (id, employee_id, created_at, created_by, updated_at, updated_by, version)
                values (:id, :empId, :now, :actor, :now, :actor, 0)
                """).param("id", UUID.randomUUID()).param("empId", empId).param("now", now)
                .param("actor", currentUser.findUserId().orElse(null)).update();
        return new PrivateProfileDto(null, null, 0L);
    }

    private EmpRow findRow(UUID id) {
        return jdbc.sql("""
                select id, external_id, staff_no, full_name, work_email, record_state,
                       status, status_effective_date, department_id, position_id, position_title,
                       academic_scheduling, revision, version
                from employees where id = :id
                """).param("id", id).query(EmployeeService::mapRow).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private EmployeeResponse toResponse(EmpRow r, boolean canRestricted) {
        Ref dept = r.departmentId() == null ? null
                : new Ref(r.departmentId(), orgLookup.getDepartment(r.departmentId()).name());
        Ref pos = r.positionId() == null ? null
                : new Ref(r.positionId(), r.positionTitle() != null ? r.positionTitle()
                        : orgLookup.getPosition(r.positionId()).title());
        Ref supervisor = reportingLines.currentSupervisor(r.id())
                .map(supId -> jdbc.sql("select full_name from employees where id = :id")
                        .param("id", supId).query(String.class).optional()
                        .map(name -> new Ref(supId, name)).orElse(null))
                .orElse(null);
        boolean hasAccount = userAccounts.findByEmployeeId(r.id()).isPresent();
        return new EmployeeResponse(
                r.id(), r.externalId(), r.staffNo(), r.fullName(), r.workEmail(),
                r.recordState(), r.status(), r.statusEffectiveDate(),
                dept, pos, supervisor, r.academicScheduling(), hasAccount,
                canRestricted ? "ALLOWED" : "RESTRICTED",
                r.revision(), r.version());
    }

    private static EmpRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new EmpRow(
                rs.getObject("id", UUID.class),
                rs.getString("external_id"),
                rs.getString("staff_no"),
                rs.getString("full_name"),
                rs.getString("work_email"),
                RecordState.valueOf(rs.getString("record_state")),
                rs.getString("status") == null ? null : EmployeeStatus.valueOf(rs.getString("status")),
                rs.getDate("status_effective_date") == null ? null : rs.getDate("status_effective_date").toLocalDate(),
                rs.getObject("department_id", UUID.class),
                rs.getObject("position_id", UUID.class),
                rs.getString("position_title"),
                rs.getBoolean("academic_scheduling"),
                rs.getLong("revision"),
                rs.getLong("version"));
    }

    private static String resolveOrderBy(Sort sort) {
        for (Sort.Order order : sort) {
            if ("fullName".equals(order.getProperty())) {
                return "lower(e.full_name) " + (order.isDescending() ? "desc" : "asc");
            }
            if ("staffNo".equals(order.getProperty())) {
                return "lower(e.staff_no) " + (order.isDescending() ? "desc" : "asc");
            }
        }
        return "lower(e.full_name) asc";
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private record EmpRow(UUID id, String externalId, String staffNo, String fullName, String workEmail,
            RecordState recordState, EmployeeStatus status, LocalDate statusEffectiveDate,
            UUID departmentId, UUID positionId, String positionTitle,
            boolean academicScheduling, long revision, long version) {
    }
}
