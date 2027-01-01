package com.kit.hrms.modules.lifecycle.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.auth.api.UserRef;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeePublication;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.PublishedChange;
import com.kit.hrms.modules.lifecycle.api.OnboardingStarter;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistProgress;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistTemplateRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistTemplateResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ChecklistType;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ClearanceStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DefaultAssignee;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.DepartureType;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.EquipmentRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.EquipmentResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.ReturnEquipmentRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.StartChecklistRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskCategory;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskResponse;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TaskStatus;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TemplateItemRequest;
import com.kit.hrms.modules.lifecycle.dto.LifecycleDtos.TemplateItemResponse;
import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import com.kit.hrms.modules.notification.api.NotificationType;
import com.kit.hrms.modules.organization.api.ReportingLines;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Onboarding & Offboarding lifecycle (LIFE-01 to LIFE-05, kept extra #5). */
@Service
public class LifecycleService implements OnboardingStarter {

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final EmployeePublication employeePublication;
    private final ReportingLines reportingLines;
    private final UserAccounts userAccounts;
    private final NotificationSender notificationSender;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;

    public LifecycleService(JdbcClient jdbc, EmployeeLookup employeeLookup, EmployeePublication employeePublication,
            ReportingLines reportingLines, UserAccounts userAccounts, NotificationSender notificationSender,
            AccessScope accessScope, CurrentUser currentUser, AuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.employeePublication = employeePublication;
        this.reportingLines = reportingLines;
        this.userAccounts = userAccounts;
        this.notificationSender = notificationSender;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    // ---- OnboardingStarter SPI ----

    @Override
    @Transactional
    public UUID startOnboarding(UUID employeeId, UUID templateId, LocalDate startDate) {
        return createChecklistInternal(employeeId, ChecklistType.ONBOARDING, templateId, startDate);
    }

    // ---- Templates ----

    @Transactional(readOnly = true)
    public List<ChecklistTemplateResponse> listTemplates(ChecklistType type, Boolean active) {
        StringBuilder sql = new StringBuilder("select id, name, type, is_default, active, version from checklist_templates where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (type != null) { sql.append(" and type = :type"); params.put("type", type.name()); }
        if (active != null) { sql.append(" and active = :active"); params.put("active", active); }
        sql.append(" order by type asc, is_default desc, name asc");
        var q = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        return q.query((rs, i) -> {
            UUID id = rs.getObject("id", UUID.class);
            return new ChecklistTemplateResponse(id, rs.getString("name"),
                    ChecklistType.valueOf(rs.getString("type")), rs.getBoolean("is_default"),
                    rs.getBoolean("active"), loadTemplateItems(id), rs.getLong("version"));
        }).list();
    }

    @Transactional(readOnly = true)
    public ChecklistTemplateResponse getTemplate(UUID id) {
        return jdbc.sql("select id, name, type, is_default, active, version from checklist_templates where id = :id")
                .param("id", id)
                .query((rs, i) -> new ChecklistTemplateResponse(
                        rs.getObject("id", UUID.class), rs.getString("name"),
                        ChecklistType.valueOf(rs.getString("type")), rs.getBoolean("is_default"),
                        rs.getBoolean("active"), loadTemplateItems(id), rs.getLong("version")))
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public ChecklistTemplateResponse createTemplate(ChecklistTemplateRequest req) {
        Instant now = clock.instant();
        if (req.isDefault()) {
            jdbc.sql("update checklist_templates set is_default = false, updated_at = :now where type = :type and is_default = true")
                    .param("now", Timestamp.from(now)).param("type", req.type().name()).update();
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into checklist_templates (id, name, type, is_default, active, created_at, updated_at, version)
                values (:id, :name, :type, :def, :active, :now, :now, 0)
                """)
                .param("id", id).param("name", req.name().strip()).param("type", req.type().name())
                .param("def", req.isDefault()).param("active", req.active()).param("now", Timestamp.from(now)).update();
        insertTemplateItems(id, req.items());
        return getTemplate(id);
    }

    @Transactional
    public ChecklistTemplateResponse updateTemplate(UUID id, ChecklistTemplateRequest req) {
        getTemplate(id);
        if (req.version() == null) throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required.");
        Instant now = clock.instant();
        if (req.isDefault()) {
            jdbc.sql("update checklist_templates set is_default = false, updated_at = :now where type = :type and is_default = true and id <> :id")
                    .param("now", Timestamp.from(now)).param("type", req.type().name()).param("id", id).update();
        }
        int updated = jdbc.sql("""
                update checklist_templates
                set name = :name, type = :type, is_default = :def, active = :active, updated_at = :now, version = version + 1
                where id = :id and version = :version
                """)
                .param("name", req.name().strip()).param("type", req.type().name())
                .param("def", req.isDefault()).param("active", req.active())
                .param("now", Timestamp.from(now)).param("id", id).param("version", req.version()).update();
        if (updated == 0) throw new AppException(CommonErrorCode.STALE_VERSION);
        jdbc.sql("delete from checklist_template_items where template_id = :id").param("id", id).update();
        insertTemplateItems(id, req.items());
        return getTemplate(id);
    }

    // ---- Checklists & tasks ----

    @Transactional(readOnly = true)
    public PagedResponse<ChecklistResponse> listChecklists(ChecklistType type, ChecklistStatus status,
            UUID departmentId, UUID employeeId, Boolean overdue, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (type != null) { where.append(" and c.type = :type"); params.put("type", type.name()); }
        if (status != null) { where.append(" and c.status = :status"); params.put("status", status.name()); }
        if (employeeId != null) { where.append(" and c.employee_id = :empId"); params.put("empId", employeeId); }
        if (departmentId != null) {
            where.append(" and exists(select 1 from employees e where e.id = c.employee_id and e.department_id = :deptId)");
            params.put("deptId", departmentId);
        }
        var q = jdbc.sql("select c.id, c.employee_id, c.type, c.start_date, c.status from checklists c" + where
                + " order by c.start_date desc, c.id desc");
        for (var e : params.entrySet()) q = q.param(e.getKey(), e.getValue());
        List<ChecklistResponse> all = q.query(this::mapChecklistRow).list().stream()
                .map(r -> toChecklistResponse(r, false))
                .toList();
        if (Boolean.TRUE.equals(overdue)) {
            all = all.stream().filter(c -> c.progress().overdue() > 0).toList();
        }
        if ("employeeName,asc".equals(sort)) {
            all = all.stream().sorted(Comparator.comparing(c -> c.employee().fullName())).toList();
        }
        long total = all.size();
        int fromIdx = Math.min(safePage * safeSize, all.size());
        int toIdx = Math.min(fromIdx + safeSize, all.size());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(all.subList(fromIdx, toIdx),
                new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional
    public ChecklistResponse startChecklist(StartChecklistRequest req) {
        UUID id = createChecklistInternal(req.employeeId(), ChecklistType.ONBOARDING, req.templateId(), req.startDate());
        return getChecklist(id);
    }

    @Transactional(readOnly = true)
    public ChecklistResponse getChecklist(UUID id) {
        ChecklistRow r = findChecklistOrThrow(id);
        return toChecklistResponse(r, true);
    }

    @Transactional
    public TaskResponse addTask(UUID checklistId, TaskRequest req) {
        ChecklistRow cl = findChecklistOrThrow(checklistId);
        if (cl.status() != ChecklistStatus.IN_PROGRESS) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Tasks can only be added to an in-progress checklist.");
        }
        Integer maxPos = jdbc.sql("select coalesce(max(position), 0) from checklist_tasks where checklist_id = :id")
                .param("id", checklistId).query(Integer.class).single();
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into checklist_tasks (id, checklist_id, position, title, category, assignee_user_id,
                    due_date, status, created_at, updated_at, version)
                values (:id, :clId, :pos, :title, :cat, :assignee, :due, 'PENDING', :now, :now, 0)
                """)
                .param("id", id).param("clId", checklistId).param("pos", (maxPos == null ? 0 : maxPos) + 1)
                .param("title", req.title().strip()).param("cat", req.category().name())
                .param("assignee", req.assigneeUserId()).param("due", req.dueDate())
                .param("now", Timestamp.from(now)).update();
        if (req.assigneeUserId() != null) {
            notificationSender.send(new NotificationCommand("task.assigned:" + id, NotificationType.TASK_ASSIGNED,
                    Set.of(req.assigneeUserId()), "New checklist task assigned",
                    "A checklist task has been assigned to you.", "/me/tasks"));
        }
        return getTaskResponse(id);
    }

    @Transactional
    public TaskResponse updateTask(UUID taskId, TaskRequest req) {
        findTaskOrThrow(taskId);
        if (req.version() == null) throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required.");
        int updated = jdbc.sql("""
                update checklist_tasks
                set title = :title, category = :cat, assignee_user_id = :assignee, due_date = :due,
                    updated_at = :now, version = version + 1
                where id = :id and version = :version
                """)
                .param("title", req.title().strip()).param("cat", req.category().name())
                .param("assignee", req.assigneeUserId()).param("due", req.dueDate())
                .param("now", Timestamp.from(clock.instant())).param("id", taskId).param("version", req.version())
                .update();
        if (updated == 0) throw new AppException(CommonErrorCode.STALE_VERSION);
        return getTaskResponse(taskId);
    }

    @Transactional
    public TaskResponse completeTask(UUID taskId, String note) {
        TaskRow task = findTaskOrThrow(taskId);
        boolean canManage = currentUser.has(Permissions.LIFECYCLE_MANAGE);
        boolean isAssignee = currentUser.userId().equals(task.assigneeUserId());
        if (!canManage && !isAssignee) {
            throw new AppException(CommonErrorCode.ACCESS_DENIED, "Only the assigned user or HR can complete this task.");
        }
        if (task.status() != TaskStatus.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This task is not pending.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update checklist_tasks
                set status = 'COMPLETED', completed_by = :actor, completed_at = :now,
                    note = :note, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId()).param("now", Timestamp.from(now))
                .param("note", note == null ? null : note.strip()).param("id", taskId).update();
        maybeCompleteChecklist(task.checklistId(), now);
        return getTaskResponse(taskId);
    }

    @Transactional
    public TaskResponse reopenTask(UUID taskId, String reason) {
        TaskRow task = findTaskOrThrow(taskId);
        if (task.status() == TaskStatus.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This task is already pending.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update checklist_tasks
                set status = 'PENDING', completed_by = null, completed_at = null, waive_reason = null,
                    note = :reason, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("reason", reason.strip()).param("now", Timestamp.from(now)).param("id", taskId).update();
        jdbc.sql("update checklists set status = 'IN_PROGRESS', completed_at = null, updated_at = :now, version = version + 1 where id = :clId and status = 'COMPLETED'")
                .param("now", Timestamp.from(now)).param("clId", task.checklistId()).update();
        return getTaskResponse(taskId);
    }

    @Transactional
    public TaskResponse waiveTask(UUID taskId, String reason) {
        TaskRow task = findTaskOrThrow(taskId);
        if (task.status() != TaskStatus.PENDING) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a pending task can be waived.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update checklist_tasks
                set status = 'WAIVED', waive_reason = :reason, completed_by = :actor, completed_at = :now,
                    updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("reason", reason.strip()).param("actor", currentUser.userId())
                .param("now", Timestamp.from(now)).param("id", taskId).update();
        audit.record(AuditEntry.business("lifecycle.task.waive", "ChecklistTask", taskId, task.employeeId(),
                new FieldChange("status", "PENDING", "WAIVED")));
        maybeCompleteChecklist(task.checklistId(), now);
        return getTaskResponse(taskId);
    }

    @Transactional(readOnly = true)
    public List<ChecklistResponse> myChecklists() {
        UUID empId = currentUser.employeeId();
        return jdbc.sql("select id, employee_id, type, start_date, status from checklists where employee_id = :empId order by start_date desc")
                .param("empId", empId)
                .query(this::mapChecklistRow)
                .list().stream()
                .map(r -> toChecklistResponse(r, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public PagedResponse<TaskResponse> myTasks(TaskStatus status, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        StringBuilder where = new StringBuilder(" where t.assignee_user_id = :uid");
        Map<String, Object> params = new HashMap<>();
        params.put("uid", currentUser.userId());
        if (status != null) {
            where.append(" and t.status = :status");
            params.put("status", status.name());
        }
        var countQ = jdbc.sql("select count(*) from checklist_tasks t" + where);
        var listQ = jdbc.sql(TASK_SELECT + where + " order by t.due_date asc, t.id asc limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<TaskResponse> items = toTaskResponses(listQ.param("limit", safeSize).param("offset", safePage * safeSize)
                .query(this::mapTaskRow).list());
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(items, new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    // ---- Departures & Clearance ----

    @Transactional(readOnly = true)
    public PagedResponse<DepartureResponse> listDepartures(DepartureStatus status, ClearanceStatus clearanceStatus,
            DepartureType type, LocalDate from, LocalDate to, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (status != null) { where.append(" and d.status = :status"); params.put("status", status.name()); }
        if (clearanceStatus != null) { where.append(" and d.clearance_status = :cs"); params.put("cs", clearanceStatus.name()); }
        if (type != null) { where.append(" and d.type = :type"); params.put("type", type.name()); }
        if (from != null) { where.append(" and d.departure_date >= :from"); params.put("from", from); }
        if (to != null) { where.append(" and d.departure_date <= :to"); params.put("to", to); }
        String orderBy = "departureDate,asc".equals(sort)
                ? " order by d.departure_date asc, d.id asc"
                : " order by d.departure_date desc, d.id desc";

        var countQ = jdbc.sql("select count(*) from departures d" + where);
        var listQ = jdbc.sql(DEP_SELECT + where + orderBy + " limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<DepartureResponse> items = listQ.param("limit", safeSize).param("offset", safePage * safeSize)
                .query(this::mapDepartureRow).list().stream()
                .map(r -> toDepartureResponse(r, false))
                .toList();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(items, new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional
    public DepartureResponse createDeparture(DepartureRequest req) {
        if (req.employeeId() == null) throw new AppException(CommonErrorCode.VALIDATION_FAILED, "employeeId is required.");
        employeeLookup.get(req.employeeId());
        accessScope.requireNotSelf(req.employeeId());

        UUID checklistId = createChecklistInternal(req.employeeId(), ChecklistType.OFFBOARDING,
                req.templateId(), req.departureDate());
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into departures (id, employee_id, departure_date, type, reason, status,
                        clearance_status, checklist_id, created_at, updated_at, version)
                    values (:id, :empId, :date, :type, :reason, 'PLANNED', 'PENDING', :clId, :now, :now, 0)
                    """)
                    .param("id", id).param("empId", req.employeeId()).param("date", req.departureDate())
                    .param("type", req.type().name()).param("reason", req.reason().strip())
                    .param("clId", checklistId).param("now", Timestamp.from(now)).update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(LifecycleErrorCode.DEPARTURE_EXISTS);
        }

        audit.record(AuditEntry.business("lifecycle.departure.create", "Departure", id, req.employeeId(),
                new FieldChange("departureDate", null, req.departureDate().toString()),
                new FieldChange("type", null, req.type().name())));

        // Rule 8: past or today departure ends access in the same request
        if (!req.departureDate().isAfter(LocalDate.now(clock))) {
            finalizeDeparture(id, req.employeeId(), req.departureDate(), req.type());
        }
        return getDeparture(id);
    }

    @Transactional(readOnly = true)
    public DepartureResponse getDeparture(UUID id) {
        return toDepartureResponse(findDepartureOrThrow(id), true);
    }

    @Transactional
    public DepartureResponse updateDeparture(UUID id, DepartureRequest req) {
        DepartureRow row = findDepartureOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (row.status() != DepartureStatus.PLANNED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a planned departure can be edited.");
        }
        if (req.version() == null) throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required.");
        int updated = jdbc.sql("""
                update departures
                set departure_date = :date, type = :type, reason = :reason, updated_at = :now, version = version + 1
                where id = :id and version = :version
                """)
                .param("date", req.departureDate()).param("type", req.type().name())
                .param("reason", req.reason().strip()).param("now", Timestamp.from(clock.instant()))
                .param("id", id).param("version", req.version()).update();
        if (updated == 0) throw new AppException(CommonErrorCode.STALE_VERSION);
        return getDeparture(id);
    }

    @Transactional
    public DepartureResponse clearDeparture(UUID id) {
        DepartureRow row = findDepartureOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (row.status() == DepartureStatus.CANCELLED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Cannot clear a cancelled departure.");
        }
        if (row.clearanceStatus() == ClearanceStatus.CLEARED) {
            return getDeparture(id);
        }

        List<String> missing = new ArrayList<>();
        if (row.checklistId() != null) {
            long pendingTasks = jdbc.sql("select count(*) from checklist_tasks where checklist_id = :clId and status = 'PENDING'")
                    .param("clId", row.checklistId()).query(Long.class).single();
            if (pendingTasks > 0) missing.add(pendingTasks + " pending checklist task(s)");
        }
        long outstandingEquip = countOutstandingEquipment(row.employeeId());
        if (outstandingEquip > 0) missing.add(outstandingEquip + " unreturned equipment item(s)");
        if (!missing.isEmpty()) {
            throw new AppException(LifecycleErrorCode.CLEARANCE_BLOCKED,
                    "Clearance blocked: " + String.join(", ", missing) + ".");
        }

        Instant now = clock.instant();
        jdbc.sql("""
                update departures
                set clearance_status = 'CLEARED', cleared_by = :actor, cleared_at = :now,
                    updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("actor", currentUser.userId()).param("now", Timestamp.from(now)).param("id", id).update();
        audit.record(AuditEntry.business("lifecycle.departure.clear", "Departure", id, row.employeeId(),
                new FieldChange("clearanceStatus", "PENDING", "CLEARED")));
        return getDeparture(id);
    }

    @Transactional
    public DepartureResponse cancelDeparture(UUID id, String reason) {
        DepartureRow row = findDepartureOrThrow(id);
        accessScope.requireNotSelf(row.employeeId());
        if (row.status() != DepartureStatus.PLANNED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a planned departure can be cancelled.");
        }
        Instant now = clock.instant();
        jdbc.sql("update departures set status = 'CANCELLED', reason = :reason, updated_at = :now, version = version + 1 where id = :id")
                .param("reason", reason.strip()).param("now", Timestamp.from(now)).param("id", id).update();
        if (row.checklistId() != null) {
            jdbc.sql("update checklists set status = 'CANCELLED', updated_at = :now, version = version + 1 where id = :clId")
                    .param("now", Timestamp.from(now)).param("clId", row.checklistId()).update();
        }
        audit.record(AuditEntry.business("lifecycle.departure.cancel", "Departure", id, row.employeeId(),
                new FieldChange("status", "PLANNED", "CANCELLED")));
        return getDeparture(id);
    }

    /** Daily 23:55 job (Rule 4) — idempotent if run multiple times. */
    @Scheduled(cron = "0 55 23 * * *", zone = "Asia/Phnom_Penh")
    @Transactional
    public int processDueDepartures() {
        LocalDate today = LocalDate.now(clock);
        List<DepartureRow> due = jdbc.sql(DEP_SELECT + " where d.status = 'PLANNED' and d.departure_date <= :today")
                .param("today", today)
                .query(this::mapDepartureRow)
                .list();
        for (DepartureRow d : due) {
            finalizeDeparture(d.id(), d.employeeId(), d.departureDate(), d.type());
        }
        return due.size();
    }

    private void finalizeDeparture(UUID departureId, UUID employeeId, LocalDate departureDate, DepartureType type) {
        Instant now = clock.instant();
        // End current appointment
        jdbc.sql("""
                update appointments
                set state = 'ENDED', end_date = :depDate, updated_at = :now, version = version + 1
                where employee_id = :empId and state = 'CURRENT'
                """)
                .param("depDate", departureDate).param("now", Timestamp.from(now)).param("empId", employeeId).update();
        // Publish SEPARATED status
        employeePublication.publish(employeeId, new PublishedChange(EmployeeStatus.SEPARATED, departureDate,
                null, null, null, false));
        // Deactivate user account immediately
        userAccounts.deactivateByEmployeeId(employeeId, "DEPARTURE_" + type.name());
        // Mark departure COMPLETED
        jdbc.sql("""
                update departures
                set status = 'COMPLETED', access_ended_at = :now, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("now", Timestamp.from(now)).param("id", departureId).update();
    }

    // ---- Equipment ----

    @Transactional(readOnly = true)
    public List<EquipmentResponse> listEquipment(UUID employeeId, Boolean returned, String q) {
        StringBuilder sql = new StringBuilder("""
                select id, employee_id, item_name, serial_no, issued_on, returned_on, return_condition, note
                from equipment_issues where 1=1
                """);
        Map<String, Object> params = new HashMap<>();
        if (employeeId != null) { sql.append(" and employee_id = :empId"); params.put("empId", employeeId); }
        if (Boolean.TRUE.equals(returned)) sql.append(" and returned_on is not null");
        else if (Boolean.FALSE.equals(returned)) sql.append(" and returned_on is null");
        if (q != null && !q.isBlank()) {
            sql.append(" and (lower(item_name) like :q or lower(coalesce(serial_no, '')) like :q)");
            params.put("q", "%" + q.strip().toLowerCase() + "%");
        }
        sql.append(" order by issued_on desc, id desc");
        var query = jdbc.sql(sql.toString());
        for (var e : params.entrySet()) query = query.param(e.getKey(), e.getValue());

        record EqRow(UUID id, UUID empId, String item, String serial, LocalDate issued, LocalDate returnedOn,
                String cond, String note) {}
        List<EqRow> rows = query.query((rs, i) -> new EqRow(
                rs.getObject("id", UUID.class), rs.getObject("employee_id", UUID.class),
                rs.getString("item_name"), rs.getString("serial_no"),
                rs.getDate("issued_on").toLocalDate(),
                rs.getDate("returned_on") == null ? null : rs.getDate("returned_on").toLocalDate(),
                rs.getString("return_condition"), rs.getString("note"))).list();
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(rows.stream().map(EqRow::empId).collect(Collectors.toSet()));
        return rows.stream().map(r -> new EquipmentResponse(r.id(), toSummary(r.empId(), emps.get(r.empId())),
                r.item(), r.serial(), r.issued(), r.returnedOn(), r.cond(), r.note())).toList();
    }

    @Transactional
    public EquipmentResponse issueEquipment(EquipmentRequest req) {
        EmployeeRef emp = employeeLookup.get(req.employeeId());
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into equipment_issues (id, employee_id, item_name, serial_no, issued_on, note,
                    created_at, updated_at, version)
                values (:id, :empId, :item, :serial, :issued, :note, :now, :now, 0)
                """)
                .param("id", id).param("empId", req.employeeId()).param("item", req.itemName().strip())
                .param("serial", req.serialNo() == null ? null : req.serialNo().strip())
                .param("issued", req.issuedOn()).param("note", req.note() == null ? null : req.note().strip())
                .param("now", Timestamp.from(now)).update();
        audit.record(AuditEntry.business("lifecycle.equipment.issue", "EquipmentIssue", id, req.employeeId(),
                new FieldChange("itemName", null, req.itemName().strip())));
        return new EquipmentResponse(id, toSummary(emp.id(), emp), req.itemName().strip(),
                req.serialNo() == null ? null : req.serialNo().strip(), req.issuedOn(), null, null,
                req.note() == null ? null : req.note().strip());
    }

    @Transactional
    public EquipmentResponse returnEquipment(UUID id, ReturnEquipmentRequest req) {
        var row = jdbc.sql("select employee_id, returned_on from equipment_issues where id = :id")
                .param("id", id)
                .query((rs, i) -> new Object[] { rs.getObject("employee_id", UUID.class), rs.getDate("returned_on") })
                .optional().orElseThrow(ResourceNotFoundException::new);
        if (row[1] != null) throw new AppException(LifecycleErrorCode.EQUIPMENT_RETURNED);
        UUID empId = (UUID) row[0];
        jdbc.sql("""
                update equipment_issues
                set returned_on = :ret, return_condition = :cond, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("ret", req.returnedOn()).param("cond", req.returnCondition().strip())
                .param("now", Timestamp.from(clock.instant())).param("id", id).update();
        audit.record(AuditEntry.business("lifecycle.equipment.return", "EquipmentIssue", id, empId,
                new FieldChange("returnedOn", null, req.returnedOn().toString())));
        return listEquipment(empId, null, null).stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    // ---- Internal Helpers ----

    private UUID createChecklistInternal(UUID employeeId, ChecklistType type, UUID templateId, LocalDate anchorDate) {
        employeeLookup.get(employeeId);
        UUID resolvedTemplateId = templateId;
        if (resolvedTemplateId == null) {
            resolvedTemplateId = jdbc.sql("select id from checklist_templates where type = :type and is_default = true and active = true")
                    .param("type", type.name()).query(UUID.class).optional()
                    .orElseThrow(() -> new AppException(LifecycleErrorCode.NO_DEFAULT_TEMPLATE));
        }
        List<TemplateItemResponse> items = loadTemplateItems(resolvedTemplateId);
        UUID clId = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into checklists (id, employee_id, type, template_id, start_date, status,
                        created_at, updated_at, version)
                    values (:id, :empId, :type, :tplId, :start, 'IN_PROGRESS', :now, :now, 0)
                    """)
                    .param("id", clId).param("empId", employeeId).param("type", type.name())
                    .param("tplId", resolvedTemplateId).param("start", anchorDate)
                    .param("now", Timestamp.from(now)).update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(LifecycleErrorCode.CHECKLIST_IN_PROGRESS);
        }

        for (TemplateItemResponse item : items) {
            UUID taskId = UUID.randomUUID();
            UUID assigneeUserId = resolveDefaultAssignee(employeeId, item.defaultAssignee());
            LocalDate dueDate = anchorDate.plusDays(item.dueOffsetDays());
            jdbc.sql("""
                    insert into checklist_tasks (id, checklist_id, position, title, category, assignee_user_id,
                        due_date, status, created_at, updated_at, version)
                    values (:id, :clId, :pos, :title, :cat, :assignee, :due, 'PENDING', :now, :now, 0)
                    """)
                    .param("id", taskId).param("clId", clId).param("pos", item.position())
                    .param("title", item.title()).param("cat", item.category().name())
                    .param("assignee", assigneeUserId).param("due", dueDate)
                    .param("now", Timestamp.from(now)).update();
            if (assigneeUserId != null) {
                notificationSender.send(new NotificationCommand("task.assigned:" + taskId,
                        NotificationType.TASK_ASSIGNED, Set.of(assigneeUserId),
                        "New checklist task assigned", "A checklist task has been assigned to you.", "/me/tasks"));
            }
        }
        return clId;
    }

    private UUID resolveDefaultAssignee(UUID employeeId, DefaultAssignee role) {
        return switch (role) {
            case EMPLOYEE -> userAccounts.findByEmployeeId(employeeId).map(UserRef::id).orElse(null);
            case MANAGER -> reportingLines.currentSupervisor(employeeId)
                    .flatMap(userAccounts::findByEmployeeId).map(UserRef::id).orElse(null);
            case HR -> userAccounts.findActiveUserIdsWithPermission(Permissions.LIFECYCLE_MANAGE)
                    .stream().findFirst().orElse(null);
            case SYSTEM_ADMIN -> userAccounts.findActiveUserIdsWithPermission(Permissions.USER_MANAGE)
                    .stream().findFirst().orElse(null);
        };
    }

    private void maybeCompleteChecklist(UUID checklistId, Instant now) {
        long pending = jdbc.sql("select count(*) from checklist_tasks where checklist_id = :id and status = 'PENDING'")
                .param("id", checklistId).query(Long.class).single();
        if (pending == 0) {
            jdbc.sql("update checklists set status = 'COMPLETED', completed_at = :now, updated_at = :now, version = version + 1 where id = :id and status = 'IN_PROGRESS'")
                    .param("now", Timestamp.from(now)).param("id", checklistId).update();
        }
    }

    private long countOutstandingEquipment(UUID employeeId) {
        return jdbc.sql("select count(*) from equipment_issues where employee_id = :empId and returned_on is null")
                .param("empId", employeeId).query(Long.class).single();
    }

    private List<TemplateItemResponse> loadTemplateItems(UUID templateId) {
        return jdbc.sql("""
                select id, position, title, category, default_assignee, due_offset_days
                from checklist_template_items where template_id = :id order by position asc
                """).param("id", templateId)
                .query((rs, i) -> new TemplateItemResponse(
                        rs.getObject("id", UUID.class), rs.getInt("position"), rs.getString("title"),
                        TaskCategory.valueOf(rs.getString("category")),
                        DefaultAssignee.valueOf(rs.getString("default_assignee")),
                        rs.getInt("due_offset_days"))).list();
    }

    private void insertTemplateItems(UUID templateId, List<TemplateItemRequest> items) {
        int pos = 1;
        for (TemplateItemRequest item : items) {
            jdbc.sql("""
                    insert into checklist_template_items (id, template_id, position, title, category,
                        default_assignee, due_offset_days)
                    values (:id, :tplId, :pos, :title, :cat, :assignee, :offset)
                    """)
                    .param("id", UUID.randomUUID()).param("tplId", templateId).param("pos", pos++)
                    .param("title", item.title().strip()).param("cat", item.category().name())
                    .param("assignee", item.defaultAssignee().name()).param("offset", item.dueOffsetDays()).update();
        }
    }

    private ChecklistRow findChecklistOrThrow(UUID id) {
        return jdbc.sql("select id, employee_id, type, start_date, status from checklists where id = :id")
                .param("id", id).query(this::mapChecklistRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private TaskRow findTaskOrThrow(UUID id) {
        return jdbc.sql(TASK_SELECT + " where t.id = :id")
                .param("id", id).query(this::mapTaskRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private DepartureRow findDepartureOrThrow(UUID id) {
        return jdbc.sql(DEP_SELECT + " where d.id = :id")
                .param("id", id).query(this::mapDepartureRow).optional().orElseThrow(ResourceNotFoundException::new);
    }

    private ChecklistResponse toChecklistResponse(ChecklistRow r, boolean includeTasks) {
        List<TaskResponse> tasks = toTaskResponses(jdbc.sql(TASK_SELECT + " where t.checklist_id = :id order by t.position asc")
                .param("id", r.id()).query(this::mapTaskRow).list());
        int completed = (int) tasks.stream().filter(t -> t.status() == TaskStatus.COMPLETED).count();
        int waived = (int) tasks.stream().filter(t -> t.status() == TaskStatus.WAIVED).count();
        int overdue = (int) tasks.stream().filter(TaskResponse::overdue).count();
        EmployeeRef emp = employeeLookup.getAll(Set.of(r.employeeId())).get(r.employeeId());
        return new ChecklistResponse(r.id(), toSummary(r.employeeId(), emp), r.type(), r.startDate(), r.status(),
                new ChecklistProgress(tasks.size(), completed, waived, overdue),
                includeTasks ? tasks : List.of());
    }

    private TaskResponse getTaskResponse(UUID id) {
        return toTaskResponses(List.of(findTaskOrThrow(id))).getFirst();
    }

    private List<TaskResponse> toTaskResponses(List<TaskRow> rows) {
        if (rows.isEmpty()) return List.of();
        Map<UUID, EmployeeRef> emps = employeeLookup.getAll(rows.stream().map(TaskRow::employeeId).collect(Collectors.toSet()));
        Set<UUID> uids = new java.util.HashSet<>();
        for (TaskRow r : rows) {
            if (r.assigneeUserId() != null) uids.add(r.assigneeUserId());
            if (r.completedBy() != null) uids.add(r.completedBy());
        }
        Map<UUID, String> userNames = loadUserNames(uids);
        LocalDate today = LocalDate.now(clock);
        return rows.stream().map(r -> new TaskResponse(
                r.id(), r.checklistId(), toSummary(r.employeeId(), emps.get(r.employeeId())),
                r.title(), r.category(),
                r.assigneeUserId() == null ? null : new Ref(r.assigneeUserId(), userNames.getOrDefault(r.assigneeUserId(), "User")),
                r.dueDate(), r.status(),
                r.status() == TaskStatus.PENDING && r.dueDate().isBefore(today),
                r.completedBy() == null ? null : new Ref(r.completedBy(), userNames.getOrDefault(r.completedBy(), "User")),
                r.completedAt(), r.waiveReason(), r.note(), r.version())).toList();
    }

    private DepartureResponse toDepartureResponse(DepartureRow r, boolean includeChecklist) {
        EmployeeRef emp = employeeLookup.getAll(Set.of(r.employeeId())).get(r.employeeId());
        Map<UUID, String> users = r.clearedBy() == null ? Map.of() : loadUserNames(Set.of(r.clearedBy()));
        ChecklistResponse cl = (includeChecklist && r.checklistId() != null) ? getChecklist(r.checklistId()) : null;
        return new DepartureResponse(r.id(), toSummary(r.employeeId(), emp), r.departureDate(), r.type(), r.reason(),
                r.status(), r.clearanceStatus(),
                r.clearedBy() == null ? null : new Ref(r.clearedBy(), users.getOrDefault(r.clearedBy(), "HR")),
                r.clearedAt(), r.accessEndedAt(), cl, (int) countOutstandingEquipment(r.employeeId()), r.version());
    }

    private EmployeeSummary toSummary(UUID id, EmployeeRef e) {
        return e == null ? new EmployeeSummary(id, "", "", null, null)
                : new EmployeeSummary(e.id(), e.staffNo(), e.fullName(), null, e.positionTitle());
    }

    private Map<UUID, String> loadUserNames(Set<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select u.id, coalesce(e.full_name, u.username) as display_name from users u left join employees e on e.id = u.employee_id where u.id in (:ids)")
                .param("ids", userIds)
                .query((rs, i) -> { map.put(rs.getObject("id", UUID.class), rs.getString("display_name")); return null; }).list();
        return map;
    }

    private static final String TASK_SELECT = """
            select t.id, t.checklist_id, c.employee_id, t.title, t.category, t.assignee_user_id,
                   t.due_date, t.status, t.completed_by, t.completed_at, t.waive_reason, t.note, t.version
            from checklist_tasks t join checklists c on c.id = t.checklist_id
            """;

    private static final String DEP_SELECT = """
            select d.id, d.employee_id, d.departure_date, d.type, d.reason, d.status, d.clearance_status,
                   d.cleared_by, d.cleared_at, d.checklist_id, d.access_ended_at, d.version
            from departures d
            """;

    private ChecklistRow mapChecklistRow(ResultSet rs, int rowNum) throws SQLException {
        return new ChecklistRow(rs.getObject("id", UUID.class), rs.getObject("employee_id", UUID.class),
                ChecklistType.valueOf(rs.getString("type")), rs.getDate("start_date").toLocalDate(),
                ChecklistStatus.valueOf(rs.getString("status")));
    }

    private TaskRow mapTaskRow(ResultSet rs, int rowNum) throws SQLException {
        return new TaskRow(rs.getObject("id", UUID.class), rs.getObject("checklist_id", UUID.class),
                rs.getObject("employee_id", UUID.class), rs.getString("title"),
                TaskCategory.valueOf(rs.getString("category")), rs.getObject("assignee_user_id", UUID.class),
                rs.getDate("due_date").toLocalDate(), TaskStatus.valueOf(rs.getString("status")),
                rs.getObject("completed_by", UUID.class),
                rs.getTimestamp("completed_at") == null ? null : rs.getTimestamp("completed_at").toInstant(),
                rs.getString("waive_reason"), rs.getString("note"), rs.getLong("version"));
    }

    private DepartureRow mapDepartureRow(ResultSet rs, int rowNum) throws SQLException {
        return new DepartureRow(rs.getObject("id", UUID.class), rs.getObject("employee_id", UUID.class),
                rs.getDate("departure_date").toLocalDate(), DepartureType.valueOf(rs.getString("type")),
                rs.getString("reason"), DepartureStatus.valueOf(rs.getString("status")),
                ClearanceStatus.valueOf(rs.getString("clearance_status")),
                rs.getObject("cleared_by", UUID.class),
                rs.getTimestamp("cleared_at") == null ? null : rs.getTimestamp("cleared_at").toInstant(),
                rs.getObject("checklist_id", UUID.class),
                rs.getTimestamp("access_ended_at") == null ? null : rs.getTimestamp("access_ended_at").toInstant(),
                rs.getLong("version"));
    }

    private record ChecklistRow(UUID id, UUID employeeId, ChecklistType type, LocalDate startDate, ChecklistStatus status) {}
    private record TaskRow(UUID id, UUID checklistId, UUID employeeId, String title, TaskCategory category,
            UUID assigneeUserId, LocalDate dueDate, TaskStatus status, UUID completedBy, Instant completedAt,
            String waiveReason, String note, long version) {}
    private record DepartureRow(UUID id, UUID employeeId, LocalDate departureDate, DepartureType type, String reason,
            DepartureStatus status, ClearanceStatus clearanceStatus, UUID clearedBy, Instant clearedAt,
            UUID checklistId, Instant accessEndedAt, long version) {}
}
