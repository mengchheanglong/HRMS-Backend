package com.kit.hrms.modules.employment.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.workflow.AttentionItemRef;
import com.kit.hrms.common.workflow.AttentionQuery;
import com.kit.hrms.common.workflow.AttentionSource;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeePublication;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.PublishedChange;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.modules.employment.api.AppointmentState;
import com.kit.hrms.modules.employment.dto.AppointmentRequest;
import com.kit.hrms.modules.employment.dto.AppointmentResponse;
import com.kit.hrms.modules.employment.dto.StatusChangePreview;
import com.kit.hrms.modules.employment.dto.StatusChangePreview.OpenMatterItem;
import com.kit.hrms.modules.employment.dto.StatusChangeRequest;
import com.kit.hrms.modules.employment.entity.EmploymentErrorCode;
import com.kit.hrms.modules.organization.api.DepartmentRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.organization.api.PositionRef;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Appointments and employment status transitions (HRMS03). */
@Service
public class EmploymentService {

    private static final Set<String> VALID_TYPES = Set.of("FULL_TIME", "PART_TIME", "TEMPORARY");

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final EmployeePublication employeePublication;
    private final OrganizationLookup orgLookup;
    private final List<AttentionSource> attentionSources;
    private final AuditRecorder audit;
    private final CurrentUser currentUser;
    private final AccessScope accessScope;
    private final Clock clock;

    public EmploymentService(
            JdbcClient jdbc,
            EmployeeLookup employeeLookup,
            EmployeePublication employeePublication,
            OrganizationLookup orgLookup,
            List<AttentionSource> attentionSources,
            AuditRecorder audit,
            CurrentUser currentUser,
            AccessScope accessScope,
            Clock clock) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.employeePublication = employeePublication;
        this.orgLookup = orgLookup;
        this.attentionSources = attentionSources;
        this.audit = audit;
        this.currentUser = currentUser;
        this.accessScope = accessScope;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PagedResponse<AppointmentResponse> list(UUID employeeId, UUID departmentId, UUID positionId,
            AppointmentState state, Pageable pageable) {
        String where = """
                where (cast(:empId as uuid) is null or employee_id = :empId)
                  and (cast(:deptId as uuid) is null or department_id = :deptId)
                  and (cast(:posId as uuid) is null or position_id = :posId)
                  and (cast(:state as varchar) is null or state = :state)
                """;
        long total = jdbc.sql("select count(*) from appointments " + where)
                .param("empId", employeeId).param("deptId", departmentId).param("posId", positionId)
                .param("state", state == null ? null : state.name()).query(Long.class).single();

        String direction = "desc";
        Sort.Order order = pageable.getSort().getOrderFor("startDate");
        if (order != null && order.isAscending()) {
            direction = "asc";
        }
        List<ApptRow> rows = jdbc.sql("""
                select id, employee_id, appointment_type, department_id, position_id,
                       start_date, end_date, probation_end_date, state, reason, version
                from appointments
                """ + where + " order by start_date " + direction + ", id asc limit :limit offset :offset")
                .param("empId", employeeId).param("deptId", departmentId).param("posId", positionId)
                .param("state", state == null ? null : state.name())
                .param("limit", pageable.getPageSize()).param("offset", pageable.getOffset())
                .query(EmploymentService::mapRow).list();

        Set<UUID> empIds = new HashSet<>();
        for (ApptRow r : rows) {
            empIds.add(r.employeeId());
        }
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = new HashMap<>();
        Map<UUID, String> posTitles = new HashMap<>();

        List<AppointmentResponse> items = rows.stream()
                .map(r -> toResponse(r, emps, deptNames, posTitles)).toList();
        return PagedResponse.of(new PageImpl<>(items, pageable, total));
    }

    @Transactional(readOnly = true)
    public AppointmentResponse get(UUID id) {
        ApptRow row = findRow(id);
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(Set.of(row.employeeId()));
        return toResponse(row, emps, new HashMap<>(), new HashMap<>());
    }

    @Transactional
    public AppointmentResponse create(AppointmentRequest req) {
        accessScope.requireNotSelf(req.employeeId());
        validateAppointmentFields(req);

        EmployeeRef emp = employeeLookup.get(req.employeeId());
        if (emp.recordState() == RecordState.DISCARDED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Cannot create an appointment for a discarded draft.");
        }

        UUID id = UUID.randomUUID();
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                insert into appointments (id, employee_id, appointment_type, department_id, position_id,
                    start_date, end_date, probation_end_date, state, reason,
                    created_at, created_by, updated_at, updated_by, version)
                values (:id, :empId, :type, :deptId, :posId, :start, :end, :prob, 'PLANNED', :reason,
                    :now, :actor, :now, :actor, 0)
                """)
                .param("id", id)
                .param("empId", req.employeeId())
                .param("type", req.appointmentType())
                .param("deptId", req.departmentId())
                .param("posId", req.positionId())
                .param("start", req.startDate())
                .param("end", req.endDate())
                .param("prob", req.probationEndDate())
                .param("reason", blankToNull(req.reason()))
                .param("now", now)
                .param("actor", currentUser.userId())
                .update();

        audit.record(AuditEntry.business("employment.appointment_created", "APPOINTMENT", id, req.employeeId(),
                new FieldChange("state", null, "PLANNED"),
                new FieldChange("startDate", null, req.startDate().toString())));
        return get(id);
    }

    @Transactional
    public AppointmentResponse update(UUID id, AppointmentRequest req) {
        ApptRow existing = findRow(id);
        accessScope.requireNotSelf(existing.employeeId());
        if (req.version() == null || existing.version() != req.version()) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        if (existing.state() != AppointmentState.PLANNED && existing.state() != AppointmentState.CURRENT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only planned or current appointments can be edited.");
        }
        if (existing.state() == AppointmentState.CURRENT && blankToNull(req.reason()) == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "A reason is required to correct a current appointment.");
        }
        validateAppointmentFields(req);

        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update appointments
                set appointment_type = :type, department_id = :deptId, position_id = :posId,
                    start_date = :start, end_date = :end, probation_end_date = :prob, reason = :reason,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id and version = :version
                """)
                .param("type", req.appointmentType())
                .param("deptId", req.departmentId())
                .param("posId", req.positionId())
                .param("start", req.startDate())
                .param("end", req.endDate())
                .param("prob", req.probationEndDate())
                .param("reason", blankToNull(req.reason()))
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("id", id)
                .param("version", req.version())
                .update();

        if (existing.state() == AppointmentState.CURRENT) {
            PositionRef pos = orgLookup.getPosition(req.positionId());
            employeePublication.publish(existing.employeeId(),
                    new PublishedChange(null, null, req.departmentId(), req.positionId(), pos.title(), false));
        }

        audit.record(AuditEntry.business("employment.appointment_updated", "APPOINTMENT", id, existing.employeeId()));
        return get(id);
    }

    @Transactional
    public AppointmentResponse cancel(UUID id, String reason) {
        ApptRow existing = findRow(id);
        accessScope.requireNotSelf(existing.employeeId());
        if (existing.state() != AppointmentState.PLANNED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only planned appointments can be cancelled.");
        }
        if (reason == null || reason.isBlank()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "A reason is required to cancel an appointment.");
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update appointments set state = 'CANCELLED', reason = :reason,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id
                """).param("reason", reason.trim()).param("now", now).param("actor", currentUser.userId())
                .param("id", id).update();

        audit.record(AuditEntry.business("employment.appointment_cancelled", "APPOINTMENT", id, existing.employeeId(),
                new FieldChange("state", "PLANNED", "CANCELLED")));
        return get(id);
    }

    @Transactional
    public AppointmentResponse apply(UUID id) {
        ApptRow planned = findRow(id);
        accessScope.requireNotSelf(planned.employeeId());
        if (planned.state() != AppointmentState.PLANNED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a planned appointment can be applied.");
        }
        LocalDate today = LocalDate.now(clock);
        if (planned.startDate().isAfter(today)) {
            throw new AppException(EmploymentErrorCode.APPOINTMENT_NOT_DUE);
        }

        EmployeeRef emp = employeeLookup.get(planned.employeeId());
        PositionRef pos = orgLookup.getPosition(planned.positionId());
        if (!pos.active()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Position is not active.");
        }
        if (planned.departmentId() != null && !orgLookup.getDepartment(planned.departmentId()).active()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Unit is not active.");
        }

        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        // Check if a CURRENT appointment exists; if so, end it on the day before planned.startDate
        jdbc.sql("select id, start_date from appointments where employee_id = :empId and state = 'CURRENT' for update")
                .param("empId", planned.employeeId())
                .query((rs, i) -> Map.entry(rs.getObject("id", UUID.class), rs.getDate("start_date").toLocalDate()))
                .optional()
                .ifPresent(cur -> {
                    if (!planned.startDate().isAfter(cur.getValue())) {
                        throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                                "New appointment start date must be after the current appointment start date.");
                    }
                    LocalDate endDate = planned.startDate().minusDays(1);
                    jdbc.sql("""
                            update appointments set state = 'ENDED', end_date = :endDate,
                                updated_at = :now, updated_by = :actor, version = version + 1
                            where id = :id
                            """).param("endDate", endDate).param("now", now).param("actor", currentUser.userId())
                            .param("id", cur.getKey()).update();
                });

        jdbc.sql("""
                update appointments set state = 'CURRENT', updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id
                """).param("now", now).param("actor", currentUser.userId()).param("id", id).update();

        boolean isRegistration = emp.recordState() == RecordState.DRAFT;
        long revision = employeePublication.publish(planned.employeeId(), new PublishedChange(
                isRegistration ? EmployeeStatus.ACTIVE : null,
                isRegistration ? planned.startDate() : null,
                planned.departmentId(),
                planned.positionId(),
                pos.title(),
                isRegistration));

        if (isRegistration) {
            recordStatusHistory(planned.employeeId(), null, EmployeeStatus.ACTIVE, planned.startDate(),
                    planned.reason() != null ? planned.reason() : "Initial registration", revision);
            audit.record(AuditEntry.business("employment.employee_registered", "APPOINTMENT", id, planned.employeeId(),
                    new FieldChange("status", null, "ACTIVE")));
        } else {
            audit.record(AuditEntry.business("employment.appointment_applied", "APPOINTMENT", id, planned.employeeId(),
                    new FieldChange("state", "PLANNED", "CURRENT")));
        }
        return get(id);
    }

    @Transactional(readOnly = true)
    public StatusChangePreview previewStatusChange(UUID employeeId, EmployeeStatus toStatus) {
        EmployeeRef emp = employeeLookup.get(employeeId);
        if (emp.recordState() != RecordState.REGISTERED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only registered employees can change status.");
        }
        validateTransition(emp.status(), toStatus);
        boolean accessEnds = toStatus != EmployeeStatus.ACTIVE;
        List<OpenMatterItem> matters = openMatters(employeeId);
        return new StatusChangePreview(emp.status(), toStatus, accessEnds, matters);
    }

    @Transactional(readOnly = true)
    public List<OpenMatterItem> openMatters(UUID employeeId) {
        employeeLookup.get(employeeId);
        AttentionQuery query = new AttentionQuery(employeeId, currentUser.permissions());
        List<OpenMatterItem> out = new ArrayList<>();
        for (AttentionSource source : attentionSources) {
            for (AttentionItemRef item : source.items(query)) {
                out.add(new OpenMatterItem(item.kind(), item.date(), item.linkPath()));
            }
        }
        return List.copyOf(out);
    }

    @Transactional
    public Map<String, Object> applyStatusChange(UUID employeeId, StatusChangeRequest req) {
        accessScope.requireNotSelf(employeeId);
        EmployeeRef emp = employeeLookup.get(employeeId);
        if (emp.recordState() != RecordState.REGISTERED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only registered employees can change status.");
        }
        Long empVersion = jdbc.sql("select version from employees where id = :id").param("id", employeeId)
                .query(Long.class).single();
        if (!Objects.equals(empVersion, req.version())) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }

        validateTransition(emp.status(), req.status());
        LocalDate today = LocalDate.now(clock);
        if (req.effectiveDate().isAfter(today)
                || (emp.statusEffectiveDate() != null && req.effectiveDate().isBefore(emp.statusEffectiveDate()))) {
            throw new AppException(EmploymentErrorCode.EFFECTIVE_DATE_INVALID);
        }

        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        UUID deptId = null;
        UUID posId = null;
        String posTitle = null;

        if (req.status() == EmployeeStatus.SEPARATED) {
            // End current appointment in the same transaction (Rule 8)
            jdbc.sql("""
                    update appointments set state = 'ENDED', end_date = greatest(start_date, :effDate),
                        updated_at = :now, updated_by = :actor, version = version + 1
                    where employee_id = :empId and state = 'CURRENT'
                    """).param("effDate", req.effectiveDate()).param("now", now)
                    .param("actor", currentUser.userId()).param("empId", employeeId).update();
        } else if (emp.status() == EmployeeStatus.SEPARATED && req.status() == EmployeeStatus.ACTIVE) {
            // Return from SEPARATED requires a new planned appointment
            if (req.appointmentId() == null) {
                throw new AppException(EmploymentErrorCode.APPOINTMENT_REQUIRED);
            }
            ApptRow planned = findRow(req.appointmentId());
            if (!planned.employeeId().equals(employeeId) || planned.state() != AppointmentState.PLANNED) {
                throw new AppException(CommonErrorCode.INVALID_STATE, "Appointment must be PLANNED for this employee.");
            }
            if (planned.startDate().isAfter(today)) {
                throw new AppException(EmploymentErrorCode.APPOINTMENT_NOT_DUE);
            }
            PositionRef pos = orgLookup.getPosition(planned.positionId());
            jdbc.sql("""
                    update appointments set state = 'CURRENT', updated_at = :now, updated_by = :actor, version = version + 1
                    where id = :id
                    """).param("now", now).param("actor", currentUser.userId()).param("id", planned.id()).update();
            deptId = planned.departmentId();
            posId = planned.positionId();
            posTitle = pos.title();
        }

        long newRevision = employeePublication.publish(employeeId, new PublishedChange(
                req.status(), req.effectiveDate(), deptId, posId, posTitle, false));

        recordStatusHistory(employeeId, emp.status(), req.status(), req.effectiveDate(), req.reason().trim(), newRevision);

        audit.record(AuditEntry.business("employment.status_changed", "EMPLOYEE", employeeId, employeeId,
                new FieldChange("status", emp.status().name(), req.status().name()),
                new FieldChange("statusEffectiveDate",
                        emp.statusEffectiveDate() == null ? null : emp.statusEffectiveDate().toString(),
                        req.effectiveDate().toString())));

        return Map.of(
                "employeeId", employeeId,
                "status", req.status().name(),
                "effectiveDate", req.effectiveDate().toString(),
                "revision", newRevision);
    }

    private void validateAppointmentFields(AppointmentRequest req) {
        if (!VALID_TYPES.contains(req.appointmentType())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Invalid appointment type.");
        }
        if (req.endDate() != null && req.endDate().isBefore(req.startDate())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "End date cannot be before start date.");
        }
        if (req.probationEndDate() != null && req.probationEndDate().isBefore(req.startDate())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Probation end date cannot be before start date.");
        }
        PositionRef pos = orgLookup.getPosition(req.positionId());
        if (!pos.active()) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Position must be active.");
        }
        if (req.departmentId() != null) {
            DepartmentRef dept = orgLookup.getDepartment(req.departmentId());
            if (!dept.active()) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Unit must be active.");
            }
        }
    }

    private static void validateTransition(EmployeeStatus from, EmployeeStatus to) {
        if (from == null || to == null || from == to) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Status transition is not allowed.");
        }
        boolean allowed = (from == EmployeeStatus.ACTIVE && (to == EmployeeStatus.INACTIVE || to == EmployeeStatus.SEPARATED))
                || (from == EmployeeStatus.INACTIVE && (to == EmployeeStatus.ACTIVE || to == EmployeeStatus.SEPARATED))
                || (from == EmployeeStatus.SEPARATED && to == EmployeeStatus.ACTIVE);
        if (!allowed) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Status transition from " + from + " to " + to + " is not allowed.");
        }
    }

    private void recordStatusHistory(UUID employeeId, EmployeeStatus from, EmployeeStatus to,
            LocalDate effectiveDate, String reason, long revision) {
        jdbc.sql("""
                insert into employment_status_history (id, employee_id, from_status, to_status,
                    effective_date, reason, employee_revision, created_at, created_by)
                values (:id, :empId, :from, :to, :eff, :reason, :rev, :now, :actor)
                """)
                .param("id", UUID.randomUUID())
                .param("empId", employeeId)
                .param("from", from == null ? null : from.name())
                .param("to", to.name())
                .param("eff", effectiveDate)
                .param("reason", reason)
                .param("rev", revision)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC))
                .param("actor", currentUser.findUserId().orElse(null))
                .update();
    }

    private ApptRow findRow(UUID id) {
        return jdbc.sql("""
                select id, employee_id, appointment_type, department_id, position_id,
                       start_date, end_date, probation_end_date, state, reason, version
                from appointments where id = :id
                """).param("id", id).query(EmploymentService::mapRow).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private AppointmentResponse toResponse(ApptRow r, Map<UUID, EmployeeRef> emps,
            Map<UUID, String> deptNames, Map<UUID, String> posTitles) {
        EmployeeRef emp = emps.get(r.employeeId());
        String posTitle = posTitles.computeIfAbsent(r.positionId(), id -> orgLookup.getPosition(id).title());
        String deptName = r.departmentId() == null ? null
                : deptNames.computeIfAbsent(r.departmentId(), id -> orgLookup.getDepartment(id).name());
        String empDeptName = (emp == null || emp.departmentId() == null) ? null
                : deptNames.computeIfAbsent(emp.departmentId(), id -> orgLookup.getDepartment(id).name());
        EmployeeSummary summary = emp == null ? null
                : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), empDeptName, emp.positionTitle());
        return new AppointmentResponse(
                r.id(), summary, r.appointmentType(),
                new Ref(r.positionId(), posTitle),
                r.departmentId() == null ? null : new Ref(r.departmentId(), deptName),
                r.startDate(), r.endDate(), r.probationEndDate(),
                r.state(), r.reason(), r.version());
    }

    private static ApptRow mapRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new ApptRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getString("appointment_type"),
                rs.getObject("department_id", UUID.class),
                rs.getObject("position_id", UUID.class),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date") == null ? null : rs.getDate("end_date").toLocalDate(),
                rs.getDate("probation_end_date") == null ? null : rs.getDate("probation_end_date").toLocalDate(),
                AppointmentState.valueOf(rs.getString("state")),
                rs.getString("reason"),
                rs.getLong("version"));
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private record ApptRow(UUID id, UUID employeeId, String appointmentType, UUID departmentId, UUID positionId,
            LocalDate startDate, LocalDate endDate, LocalDate probationEndDate,
            AppointmentState state, String reason, long version) {
    }
}
