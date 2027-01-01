package com.kit.hrms.modules.organization.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FieldErrorDetail;
import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeePublication;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.modules.employment.api.EmploymentLookup;
import com.kit.hrms.modules.organization.dto.DepartmentRequest;
import com.kit.hrms.modules.organization.dto.DepartmentResponse;
import com.kit.hrms.modules.organization.dto.DepartmentUsageResponse;
import com.kit.hrms.modules.organization.dto.EndReportingLineRequest;
import com.kit.hrms.modules.organization.dto.OrganizationTreeNode;
import com.kit.hrms.modules.organization.dto.PositionRequest;
import com.kit.hrms.modules.organization.dto.PositionResponse;
import com.kit.hrms.modules.organization.dto.ReportingLineRequest;
import com.kit.hrms.modules.organization.dto.ReportingLineResponse;
import com.kit.hrms.modules.organization.entity.OrganizationErrorCode;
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
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organizational units, positions and direct reporting lines (HRMS02). */
@Service
public class OrganizationService {

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final ObjectProvider<EmployeePublication> employeePublication;
    private final ObjectProvider<EmploymentLookup> employmentLookup;
    private final UserAccounts userAccounts;
    private final AuditRecorder audit;
    private final CurrentUser currentUser;
    private final AccessScope accessScope;
    private final ExternalIds externalIds;
    private final Clock clock;

    public OrganizationService(
            JdbcClient jdbc,
            EmployeeLookup employeeLookup,
            ObjectProvider<EmployeePublication> employeePublication,
            ObjectProvider<EmploymentLookup> employmentLookup,
            UserAccounts userAccounts,
            AuditRecorder audit,
            CurrentUser currentUser,
            AccessScope accessScope,
            ExternalIds externalIds,
            Clock clock) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.employeePublication = employeePublication;
        this.employmentLookup = employmentLookup;
        this.userAccounts = userAccounts;
        this.audit = audit;
        this.currentUser = currentUser;
        this.accessScope = accessScope;
        this.externalIds = externalIds;
        this.clock = clock;
    }

    // ---- Departments (Units) ----

    @Transactional(readOnly = true)
    public List<DepartmentResponse> listDepartments(String status, String q) {
        String search = (q != null && !q.isBlank()) ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return jdbc.sql("""
                select id, external_id, code, name, parent_id, status, revision, version
                from departments
                where (cast(:status as varchar) is null or status = :status)
                  and (cast(:q as varchar) is null or lower(code) like :q or lower(name) like :q)
                order by name asc, id asc
                """)
                .param("status", blankToNull(status))
                .param("q", search)
                .query(OrganizationService::mapDepartment)
                .list();
    }

    @Transactional(readOnly = true)
    public List<OrganizationTreeNode> tree() {
        List<DepartmentResponse> all = listDepartments(null, null);
        Map<UUID, Long> counts = new HashMap<>();
        jdbc.sql("""
                select department_id, count(*) as cnt
                from employees
                where record_state = 'REGISTERED' and status = 'ACTIVE' and department_id is not null
                group by department_id
                """).query((rs, i) -> Map.entry(rs.getObject("department_id", UUID.class), rs.getLong("cnt")))
                .list()
                .forEach(e -> counts.put(e.getKey(), e.getValue()));

        Map<UUID, List<DepartmentResponse>> byParent = new HashMap<>();
        List<DepartmentResponse> roots = new ArrayList<>();
        for (DepartmentResponse d : all) {
            if (d.parentId() == null) {
                roots.add(d);
            } else {
                byParent.computeIfAbsent(d.parentId(), k -> new ArrayList<>()).add(d);
            }
        }
        return roots.stream().map(r -> buildNode(r, byParent, counts)).toList();
    }

    @Transactional
    public DepartmentResponse createDepartment(DepartmentRequest req) {
        String code = req.code().trim();
        String name = req.name().trim();
        checkDepartmentCodeUnique(code, null);
        if (req.parentId() != null) {
            validateActiveParent(req.parentId());
        }
        UUID id = UUID.randomUUID();
        String externalId = externalIds.next(ExternalIdType.DEPARTMENT);
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                insert into departments (id, external_id, code, name, parent_id, status, revision, wire_updated_at,
                    created_at, created_by, updated_at, updated_by, version)
                values (:id, :externalId, :code, :name, :parentId, 'ACTIVE', 1, :now, :now, :actor, :now, :actor, 0)
                """)
                .param("id", id)
                .param("externalId", externalId)
                .param("code", code)
                .param("name", name)
                .param("parentId", req.parentId())
                .param("now", now)
                .param("actor", currentUser.userId())
                .update();

        audit.record(AuditEntry.business("organization.department_created", "DEPARTMENT", id, null,
                new FieldChange("code", null, code),
                new FieldChange("name", null, name)));
        return getDepartmentById(id);
    }

    @Transactional
    public DepartmentResponse updateDepartment(UUID id, DepartmentRequest req) {
        if (req.version() == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "version is required for update.");
        }
        // Lock departments table rows in deterministic order to prevent concurrent cycle creation (FR-HRMS-02-02)
        jdbc.sql("select id from departments order by id for update").query(UUID.class).list();

        DepartmentResponse existing = getDepartmentById(id);
        if (existing.version() != req.version()) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        String code = req.code().trim();
        String name = req.name().trim();
        checkDepartmentCodeUnique(code, id);

        if (req.parentId() != null) {
            if (req.parentId().equals(id)) {
                throw new AppException(OrganizationErrorCode.HIERARCHY_CYCLE);
            }
            validateActiveParent(req.parentId());
            if (wouldCreateDepartmentCycle(id, req.parentId())) {
                throw new AppException(OrganizationErrorCode.HIERARCHY_CYCLE);
            }
        }

        boolean publishedChanged = !existing.code().equals(code)
                || !existing.name().equals(name)
                || !Objects.equals(existing.parentId(), req.parentId());
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                update departments
                set code = :code, name = :name, parent_id = :parentId,
                    revision = case when :pub then revision + 1 else revision end,
                    wire_updated_at = case when :pub then :now else wire_updated_at end,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id and version = :version
                """)
                .param("code", code)
                .param("name", name)
                .param("parentId", req.parentId())
                .param("pub", publishedChanged)
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("id", id)
                .param("version", req.version())
                .update();

        audit.record(AuditEntry.business("organization.department_updated", "DEPARTMENT", id, null,
                new FieldChange("code", existing.code(), code),
                new FieldChange("name", existing.name(), name),
                new FieldChange("parentId", existing.parentId(), req.parentId())));
        return getDepartmentById(id);
    }

    @Transactional(readOnly = true)
    public DepartmentUsageResponse departmentUsage(UUID id) {
        getDepartmentById(id);
        long activeChildren = jdbc.sql("select count(*) from departments where parent_id = :id and status = 'ACTIVE'")
                .param("id", id).query(Long.class).single();
        long currentAppointments = jdbc.sql("""
                select count(*) from appointments a
                join employees e on e.id = a.employee_id
                where a.department_id = :id and a.state = 'CURRENT' and e.status in ('ACTIVE', 'INACTIVE')
                """).param("id", id).query(Long.class).single();
        return new DepartmentUsageResponse(activeChildren, currentAppointments,
                activeChildren == 0 && currentAppointments == 0);
    }

    @Transactional
    public DepartmentResponse deactivateDepartment(UUID id) {
        DepartmentResponse existing = getDepartmentById(id);
        if ("INACTIVE".equals(existing.status())) {
            return existing;
        }
        DepartmentUsageResponse usage = departmentUsage(id);
        if (!usage.canDeactivate()) {
            throw new AppException(OrganizationErrorCode.UNIT_IN_USE,
                    "Unit has " + usage.activeChildUnits() + " active child unit(s) and "
                            + usage.currentAppointments() + " current appointment(s).");
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update departments
                set status = 'INACTIVE', revision = revision + 1, wire_updated_at = :now,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id
                """).param("now", now).param("actor", currentUser.userId()).param("id", id).update();

        audit.record(AuditEntry.business("organization.department_deactivated", "DEPARTMENT", id, null,
                new FieldChange("status", "ACTIVE", "INACTIVE")));
        return getDepartmentById(id);
    }

    @Transactional
    public DepartmentResponse activateDepartment(UUID id) {
        DepartmentResponse existing = getDepartmentById(id);
        if ("ACTIVE".equals(existing.status())) {
            return existing;
        }
        if (existing.parentId() != null) {
            validateActiveParent(existing.parentId());
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update departments
                set status = 'ACTIVE', revision = revision + 1, wire_updated_at = :now,
                    updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id
                """).param("now", now).param("actor", currentUser.userId()).param("id", id).update();

        audit.record(AuditEntry.business("organization.department_activated", "DEPARTMENT", id, null,
                new FieldChange("status", "INACTIVE", "ACTIVE")));
        return getDepartmentById(id);
    }

    // ---- Positions ----

    @Transactional(readOnly = true)
    public List<PositionResponse> listPositions(String status, String q) {
        String search = (q != null && !q.isBlank()) ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%" : null;
        return jdbc.sql("""
                select id, code, title, status, version
                from positions
                where (cast(:status as varchar) is null or status = :status)
                  and (cast(:q as varchar) is null or lower(code) like :q or lower(title) like :q)
                order by title asc, id asc
                """)
                .param("status", blankToNull(status))
                .param("q", search)
                .query(OrganizationService::mapPosition)
                .list();
    }

    @Transactional
    public PositionResponse createPosition(PositionRequest req) {
        String code = req.code().trim();
        String title = req.title().trim();
        checkPositionCodeUnique(code, null);
        UUID id = UUID.randomUUID();
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                insert into positions (id, code, title, status, created_at, created_by, updated_at, updated_by, version)
                values (:id, :code, :title, 'ACTIVE', :now, :actor, :now, :actor, 0)
                """)
                .param("id", id).param("code", code).param("title", title)
                .param("now", now).param("actor", currentUser.userId()).update();

        audit.record(AuditEntry.business("organization.position_created", "POSITION", id, null,
                new FieldChange("code", null, code), new FieldChange("title", null, title)));
        return getPositionById(id);
    }

    @Transactional
    public PositionResponse updatePosition(UUID id, PositionRequest req) {
        if (req.version() == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "version is required for update.");
        }
        PositionResponse existing = getPositionById(id);
        if (existing.version() != req.version()) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        String code = req.code().trim();
        String title = req.title().trim();
        checkPositionCodeUnique(code, id);
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);

        jdbc.sql("""
                update positions
                set code = :code, title = :title, updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id and version = :version
                """)
                .param("code", code).param("title", title).param("now", now)
                .param("actor", currentUser.userId()).param("id", id).param("version", req.version()).update();

        if (!existing.title().equals(title)) {
            EmployeePublication pub = employeePublication.getIfAvailable();
            if (pub != null) {
                pub.positionTitleChanged(id, title);
            }
        }

        audit.record(AuditEntry.business("organization.position_updated", "POSITION", id, null,
                new FieldChange("code", existing.code(), code), new FieldChange("title", existing.title(), title)));
        return getPositionById(id);
    }

    @Transactional
    public PositionResponse deactivatePosition(UUID id) {
        PositionResponse existing = getPositionById(id);
        if ("INACTIVE".equals(existing.status())) {
            return existing;
        }
        EmploymentLookup empLookup = employmentLookup.getIfAvailable();
        boolean inUse = empLookup != null
                ? empLookup.positionHasCurrentAppointments(id)
                : jdbc.sql("""
                        select count(*) from appointments a
                        join employees e on e.id = a.employee_id
                        where a.position_id = :id and a.state = 'CURRENT' and e.status in ('ACTIVE', 'INACTIVE')
                        """).param("id", id).query(Long.class).single() > 0;
        if (inUse) {
            throw new AppException(OrganizationErrorCode.POSITION_IN_USE);
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("update positions set status = 'INACTIVE', updated_at = :now, updated_by = :actor, version = version + 1 where id = :id")
                .param("now", now).param("actor", currentUser.userId()).param("id", id).update();
        audit.record(AuditEntry.business("organization.position_deactivated", "POSITION", id, null,
                new FieldChange("status", "ACTIVE", "INACTIVE")));
        return getPositionById(id);
    }

    @Transactional
    public PositionResponse activatePosition(UUID id) {
        PositionResponse existing = getPositionById(id);
        if ("ACTIVE".equals(existing.status())) {
            return existing;
        }
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("update positions set status = 'ACTIVE', updated_at = :now, updated_by = :actor, version = version + 1 where id = :id")
                .param("now", now).param("actor", currentUser.userId()).param("id", id).update();
        audit.record(AuditEntry.business("organization.position_activated", "POSITION", id, null,
                new FieldChange("status", "INACTIVE", "ACTIVE")));
        return getPositionById(id);
    }

    // ---- Reporting lines ----

    @Transactional(readOnly = true)
    public List<ReportingLineResponse> listReportingLines(UUID employeeId, UUID supervisorEmployeeId,
            boolean includeEnded) {
        List<LineRow> rows = jdbc.sql("""
                select id, employee_id, supervisor_employee_id, started_on, ended_on, reason
                from reporting_lines
                where (cast(:employeeId as uuid) is null or employee_id = :employeeId)
                  and (cast(:supervisorId as uuid) is null or supervisor_employee_id = :supervisorId)
                  and (:includeEnded or ended_on is null)
                order by ended_on is not null asc, started_on desc, id asc
                """)
                .param("employeeId", employeeId)
                .param("supervisorId", supervisorEmployeeId)
                .param("includeEnded", includeEnded)
                .query((rs, i) -> new LineRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("employee_id", UUID.class),
                        rs.getObject("supervisor_employee_id", UUID.class),
                        rs.getDate("started_on").toLocalDate(),
                        rs.getDate("ended_on") == null ? null : rs.getDate("ended_on").toLocalDate(),
                        rs.getString("reason")))
                .list();

        Set<UUID> empIds = new HashSet<>();
        for (LineRow r : rows) {
            empIds.add(r.employeeId());
            empIds.add(r.supervisorEmployeeId());
        }
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = new HashMap<>();

        return rows.stream().map(r -> toLineResponse(r, emps, deptNames, null)).toList();
    }

    @Transactional
    public ReportingLineResponse assignReportingLine(ReportingLineRequest req) {
        accessScope.requireNotSelf(req.employeeId());
        LocalDate today = LocalDate.now(clock);
        if (req.startedOn().isAfter(today)) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Start date cannot be in the future.",
                    List.of(new FieldErrorDetail("startedOn", "FUTURE_DATE", "Start date cannot be in the future.")));
        }
        if (req.employeeId().equals(req.supervisorEmployeeId())) {
            throw new AppException(OrganizationErrorCode.REPORTING_CYCLE);
        }

        EmployeeRef employee = employeeLookup.get(req.employeeId());
        EmployeeRef supervisor = employeeLookup.get(req.supervisorEmployeeId());
        if (employee.recordState() != RecordState.REGISTERED || supervisor.recordState() != RecordState.REGISTERED) {
            throw new AppException(OrganizationErrorCode.SUPERVISOR_NOT_ELIGIBLE,
                    "Both employees must be registered.");
        }
        if (supervisor.status() != EmployeeStatus.ACTIVE) {
            throw new AppException(OrganizationErrorCode.SUPERVISOR_NOT_ELIGIBLE);
        }

        // Lock open reporting lines to prevent concurrent reporting cycles
        List<Map.Entry<UUID, UUID>> openLines = jdbc.sql("""
                select employee_id, supervisor_employee_id from reporting_lines
                where ended_on is null order by id for update
                """).query((rs, i) -> Map.entry(
                        rs.getObject("employee_id", UUID.class),
                        rs.getObject("supervisor_employee_id", UUID.class))).list();

        Map<UUID, UUID> supMap = new HashMap<>();
        for (var e : openLines) {
            supMap.put(e.getKey(), e.getValue());
        }
        supMap.put(req.employeeId(), req.supervisorEmployeeId());
        UUID cur = req.supervisorEmployeeId();
        Set<UUID> visited = new HashSet<>();
        visited.add(req.employeeId());
        while (cur != null) {
            if (!visited.add(cur)) {
                throw new AppException(OrganizationErrorCode.REPORTING_CYCLE);
            }
            cur = supMap.get(cur);
        }

        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        // End existing open line if any
        jdbc.sql("""
                update reporting_lines
                set ended_on = greatest(started_on, :endDate), updated_at = :now, updated_by = :actor, version = version + 1
                where employee_id = :employeeId and ended_on is null
                """)
                .param("endDate", req.startedOn())
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("employeeId", req.employeeId())
                .update();

        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on, reason,
                    created_at, created_by, updated_at, updated_by, version)
                values (:id, :employeeId, :supervisorId, :startedOn, :reason, :now, :actor, :now, :actor, 0)
                """)
                .param("id", id)
                .param("employeeId", req.employeeId())
                .param("supervisorId", req.supervisorEmployeeId())
                .param("startedOn", req.startedOn())
                .param("reason", req.reason().trim())
                .param("now", now)
                .param("actor", currentUser.userId())
                .update();

        audit.record(AuditEntry.business("organization.reporting_line_assigned", "REPORTING_LINE", id,
                req.employeeId(), new FieldChange("supervisorEmployeeId", null, req.supervisorEmployeeId())));

        Map<UUID, EmployeeRef> emps = Map.of(employee.id(), employee, supervisor.id(), supervisor);
        return toLineResponse(new LineRow(id, req.employeeId(), req.supervisorEmployeeId(), req.startedOn(),
                null, req.reason().trim()), emps, new HashMap<>(), 0);
    }

    @Transactional
    public ReportingLineResponse endReportingLine(UUID id, EndReportingLineRequest req) {
        LineRow existing = jdbc.sql("""
                select id, employee_id, supervisor_employee_id, started_on, ended_on, reason
                from reporting_lines where id = :id
                """)
                .param("id", id)
                .query((rs, i) -> new LineRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("employee_id", UUID.class),
                        rs.getObject("supervisor_employee_id", UUID.class),
                        rs.getDate("started_on").toLocalDate(),
                        rs.getDate("ended_on") == null ? null : rs.getDate("ended_on").toLocalDate(),
                        rs.getString("reason")))
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        accessScope.requireNotSelf(existing.employeeId());
        if (existing.endedOn() != null) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This reporting line has already ended.");
        }
        if (req.endedOn().isBefore(existing.startedOn())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "End date cannot be before start date.");
        }

        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        jdbc.sql("""
                update reporting_lines
                set ended_on = :endedOn, reason = :reason, updated_at = :now, updated_by = :actor, version = version + 1
                where id = :id
                """)
                .param("endedOn", req.endedOn())
                .param("reason", req.reason().trim())
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("organization.reporting_line_ended", "REPORTING_LINE", id,
                existing.employeeId(), new FieldChange("endedOn", null, req.endedOn())));

        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(Set.of(existing.employeeId(), existing.supervisorEmployeeId()));
        return toLineResponse(new LineRow(id, existing.employeeId(), existing.supervisorEmployeeId(),
                existing.startedOn(), req.endedOn(), req.reason().trim()), emps, new HashMap<>(), 0);
    }

    // ---- Helpers ----

    private DepartmentResponse getDepartmentById(UUID id) {
        return jdbc.sql("""
                select id, external_id, code, name, parent_id, status, revision, version
                from departments where id = :id
                """).param("id", id).query(OrganizationService::mapDepartment).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private PositionResponse getPositionById(UUID id) {
        return jdbc.sql("select id, code, title, status, version from positions where id = :id")
                .param("id", id).query(OrganizationService::mapPosition).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private void checkDepartmentCodeUnique(String code, UUID excludeId) {
        Integer count = jdbc.sql("""
                select count(*) from departments
                where lower(code) = lower(:code) and (cast(:exclude as uuid) is null or id <> :exclude)
                """).param("code", code).param("exclude", excludeId).query(Integer.class).single();
        if (count > 0) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Unit code already exists.",
                    List.of(new FieldErrorDetail("code", "DUPLICATE", "Unit code already exists.")));
        }
    }

    private void checkPositionCodeUnique(String code, UUID excludeId) {
        Integer count = jdbc.sql("""
                select count(*) from positions
                where lower(code) = lower(:code) and (cast(:exclude as uuid) is null or id <> :exclude)
                """).param("code", code).param("exclude", excludeId).query(Integer.class).single();
        if (count > 0) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Position code already exists.",
                    List.of(new FieldErrorDetail("code", "DUPLICATE", "Position code already exists.")));
        }
    }

    private void validateActiveParent(UUID parentId) {
        DepartmentResponse parent = getDepartmentById(parentId);
        if (!"ACTIVE".equals(parent.status())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Parent unit must be active.");
        }
    }

    private boolean wouldCreateDepartmentCycle(UUID movingId, UUID newParentId) {
        Map<UUID, UUID> parents = new HashMap<>();
        jdbc.sql("select id, parent_id from departments").query((rs, i) -> {
            parents.put(rs.getObject("id", UUID.class), rs.getObject("parent_id", UUID.class));
            return null;
        }).list();
        UUID cur = newParentId;
        Set<UUID> visited = new HashSet<>();
        visited.add(movingId);
        while (cur != null) {
            if (!visited.add(cur)) {
                return true;
            }
            cur = parents.get(cur);
        }
        return false;
    }

    private OrganizationTreeNode buildNode(DepartmentResponse d, Map<UUID, List<DepartmentResponse>> byParent,
            Map<UUID, Long> counts) {
        List<OrganizationTreeNode> children = byParent.getOrDefault(d.id(), List.of()).stream()
                .map(c -> buildNode(c, byParent, counts))
                .toList();
        return new OrganizationTreeNode(d.id(), d.externalId(), d.code(), d.name(), d.parentId(),
                d.status(), counts.getOrDefault(d.id(), 0L), d.revision(), d.version(), children);
    }

    private ReportingLineResponse toLineResponse(LineRow r, Map<UUID, EmployeeRef> emps,
            Map<UUID, String> deptNames, Integer movedItems) {
        EmployeeRef emp = emps.get(r.employeeId());
        EmployeeRef sup = emps.get(r.supervisorEmployeeId());
        boolean eligible = sup != null && sup.status() == EmployeeStatus.ACTIVE
                && userAccounts.hasRole(sup.id(), "SUPERVISOR");
        return new ReportingLineResponse(
                r.id(),
                toSummary(emp, deptNames),
                toSummary(sup, deptNames),
                eligible,
                r.startedOn(),
                r.endedOn(),
                r.reason(),
                movedItems);
    }

    private EmployeeSummary toSummary(EmployeeRef emp, Map<UUID, String> deptNames) {
        if (emp == null) {
            return null;
        }
        String deptName = emp.departmentId() == null ? null : deptNames.computeIfAbsent(emp.departmentId(),
                id -> jdbc.sql("select name from departments where id = :id").param("id", id)
                        .query(String.class).optional().orElse(null));
        return new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), deptName, emp.positionTitle());
    }

    private static DepartmentResponse mapDepartment(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new DepartmentResponse(
                rs.getObject("id", UUID.class),
                rs.getString("external_id"),
                rs.getString("code"),
                rs.getString("name"),
                rs.getObject("parent_id", UUID.class),
                rs.getString("status"),
                rs.getLong("revision"),
                rs.getLong("version"));
    }

    private static PositionResponse mapPosition(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new PositionResponse(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("title"),
                rs.getString("status"),
                rs.getLong("version"));
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private record LineRow(UUID id, UUID employeeId, UUID supervisorEmployeeId,
            LocalDate startedOn, LocalDate endedOn, String reason) {
    }
}
