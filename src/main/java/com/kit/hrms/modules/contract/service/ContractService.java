package com.kit.hrms.modules.contract.service;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.contract.dto.ContractDtos.ContractRequest;
import com.kit.hrms.modules.contract.dto.ContractDtos.ContractResponse;
import com.kit.hrms.modules.contract.dto.ContractDtos.ContractState;
import com.kit.hrms.modules.contract.dto.ContractDtos.EndContractRequest;
import com.kit.hrms.modules.contract.dto.ContractDtos.RenewalStatus;
import com.kit.hrms.modules.contract.dto.ContractDtos.RenewalStatusRequest;
import com.kit.hrms.modules.document.api.Classification;
import com.kit.hrms.modules.document.api.DocumentCategory;
import com.kit.hrms.modules.document.api.DocumentContent;
import com.kit.hrms.modules.document.api.DocumentRef;
import com.kit.hrms.modules.document.api.DocumentStore;
import com.kit.hrms.modules.document.api.StoreDocumentCommand;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employment.api.AppointmentRef;
import com.kit.hrms.modules.employment.api.EmploymentLookup;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ContractService {

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final EmploymentLookup employmentLookup;
    private final DocumentStore documentStore;
    private final AppSettings appSettings;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;

    public ContractService(JdbcClient jdbc, EmployeeLookup employeeLookup, EmploymentLookup employmentLookup,
            DocumentStore documentStore, AppSettings appSettings, AccessScope accessScope, CurrentUser currentUser,
            AuditRecorder audit, Clock clock, PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.employmentLookup = employmentLookup;
        this.documentStore = documentStore;
        this.appSettings = appSettings;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ContractResponse> list(UUID employeeId, ContractState state, RenewalStatus renewalStatus,
            LocalDate endsBefore, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        StringBuilder where = new StringBuilder(" where 1=1");
        Map<String, Object> params = new HashMap<>();
        if (employeeId != null) {
            where.append(" and c.employee_id = :employeeId");
            params.put("employeeId", employeeId);
        }
        if (state != null) {
            where.append(" and c.state = :state");
            params.put("state", state.name());
        }
        if (renewalStatus != null) {
            where.append(" and c.renewal_status = :renewalStatus");
            params.put("renewalStatus", renewalStatus.name());
        }
        if (endsBefore != null) {
            where.append(" and c.end_date is not null and c.end_date <= :endsBefore");
            params.put("endsBefore", endsBefore);
        }

        String orderBy = switch (sort == null ? "endDate,asc" : sort) {
            case "endDate,desc" -> " order by c.end_date desc nulls last, c.id desc";
            case "startDate,asc" -> " order by c.start_date asc, c.id asc";
            case "startDate,desc" -> " order by c.start_date desc, c.id desc";
            default -> " order by c.end_date asc nulls last, c.id asc";
        };

        var countQ = jdbc.sql("select count(*) from contracts c" + where);
        var listQ = jdbc.sql(SELECT_COLUMNS + " from contracts c" + where + orderBy
                + " limit :limit offset :offset");
        for (var e : params.entrySet()) {
            countQ = countQ.param(e.getKey(), e.getValue());
            listQ = listQ.param(e.getKey(), e.getValue());
        }
        long total = countQ.query(Long.class).single();
        List<ContractRow> rows = listQ
                .param("limit", safeSize)
                .param("offset", safePage * safeSize)
                .query(this::mapRow)
                .list();

        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return new PagedResponse<>(toResponses(rows), new PagedResponse.PageMeta(safePage, safeSize, total, totalPages));
    }

    @Transactional(readOnly = true)
    public ContractResponse get(UUID id) {
        ContractRow row = findOrThrow(id);
        return toResponses(List.of(row)).getFirst();
    }

    @Transactional
    public ContractResponse create(ContractRequest request) {
        employeeLookup.get(request.employeeId());
        accessScope.requireNotSelf(request.employeeId());
        AppointmentRef appointment = employmentLookup.getAppointment(request.appointmentId());
        if (!appointment.employeeId().equals(request.employeeId())) {
            throw new AppException(ContractErrorCode.APPOINTMENT_MISMATCH);
        }
        validateDates(request.startDate(), request.endDate());

        if (request.previousContractId() != null) {
            ContractRow prev = findOrThrow(request.previousContractId());
            if (!prev.employeeId().equals(request.employeeId())) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                        "The previous contract does not belong to this employee.");
            }
            if (prev.state() != ContractState.CURRENT) {
                throw new AppException(CommonErrorCode.INVALID_STATE,
                        "A successor can only follow a current contract.");
            }
            if (prev.endDate() == null || !request.startDate().isAfter(prev.endDate())) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                        "A successor must start after the predecessor ends.");
            }
            boolean hasSuccessor = jdbc.sql("select exists(select 1 from contracts where previous_contract_id = :id)")
                    .param("id", prev.id())
                    .query(Boolean.class)
                    .single();
            if (hasSuccessor) {
                throw new AppException(ContractErrorCode.SUCCESSOR_EXISTS);
            }
        }

        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into contracts (id, employee_id, appointment_id, contract_type, start_date, end_date,
                        state, renewal_status, previous_contract_id, created_at, updated_at, version)
                    values (:id, :employeeId, :appointmentId, :contractType, :startDate, :endDate,
                        'DRAFT', 'NOT_STARTED', :prevId, :now, :now, 0)
                    """)
                    .param("id", id)
                    .param("employeeId", request.employeeId())
                    .param("appointmentId", request.appointmentId())
                    .param("contractType", request.contractType().strip())
                    .param("startDate", request.startDate())
                    .param("endDate", request.endDate())
                    .param("prevId", request.previousContractId())
                    .param("now", Timestamp.from(now))
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ContractErrorCode.SUCCESSOR_EXISTS);
        }

        audit.record(AuditEntry.business("contract.create", "Contract", id, request.employeeId(),
                new FieldChange("contractType", null, request.contractType().strip()),
                new FieldChange("startDate", null, request.startDate().toString()),
                new FieldChange("endDate", null, request.endDate() == null ? null : request.endDate().toString())));

        return get(id);
    }

    @Transactional
    public ContractResponse update(UUID id, ContractRequest request) {
        ContractRow existing = findOrThrow(id);
        accessScope.requireNotSelf(existing.employeeId());
        if (existing.state() != ContractState.DRAFT && existing.state() != ContractState.CURRENT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a draft or current contract can be edited.");
        }
        if (request.version() == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Version is required when updating a contract.");
        }
        if (existing.state() == ContractState.CURRENT
                && (request.correctionReason() == null || request.correctionReason().isBlank())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "A reason is required when correcting a current contract.");
        }
        if (!existing.employeeId().equals(request.employeeId())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Cannot change the employee on a contract.");
        }
        AppointmentRef appointment = employmentLookup.getAppointment(request.appointmentId());
        if (!appointment.employeeId().equals(existing.employeeId())) {
            throw new AppException(ContractErrorCode.APPOINTMENT_MISMATCH);
        }
        validateDates(request.startDate(), request.endDate());

        Instant now = clock.instant();
        try {
            int updated = jdbc.sql("""
                    update contracts
                    set appointment_id = :appointmentId, contract_type = :contractType,
                        start_date = :startDate, end_date = :endDate, updated_at = :now, version = version + 1
                    where id = :id and version = :version
                    """)
                    .param("appointmentId", request.appointmentId())
                    .param("contractType", request.contractType().strip())
                    .param("startDate", request.startDate())
                    .param("endDate", request.endDate())
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .param("version", request.version())
                    .update();
            if (updated == 0) {
                throw new AppException(CommonErrorCode.STALE_VERSION);
            }
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ContractErrorCode.CONTRACT_OVERLAP);
        }

        List<FieldChange> changes = new ArrayList<>();
        if (!Objects.equals(existing.contractType(), request.contractType().strip())) {
            changes.add(new FieldChange("contractType", existing.contractType(), request.contractType().strip()));
        }
        if (!Objects.equals(existing.startDate(), request.startDate())) {
            changes.add(new FieldChange("startDate", existing.startDate().toString(), request.startDate().toString()));
        }
        if (!Objects.equals(existing.endDate(), request.endDate())) {
            changes.add(new FieldChange("endDate",
                    existing.endDate() == null ? null : existing.endDate().toString(),
                    request.endDate() == null ? null : request.endDate().toString()));
        }
        if (!Objects.equals(existing.appointmentId(), request.appointmentId())) {
            changes.add(new FieldChange("appointmentId", existing.appointmentId().toString(),
                    request.appointmentId().toString()));
        }
        audit.record(new AuditEntry(AuditCategory.BUSINESS, "contract.update", "Contract", id, null,
                existing.employeeId(), AuditOutcome.SUCCESS, changes, null));

        return get(id);
    }

    @Transactional
    public ContractResponse confirm(UUID id) {
        ContractRow contract = findOrThrow(id);
        accessScope.requireNotSelf(contract.employeeId());
        if (contract.state() != ContractState.DRAFT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a draft contract can be confirmed.");
        }
        Instant now = clock.instant();
        if (contract.previousContractId() != null) {
            ContractRow prev = findOrThrow(contract.previousContractId());
            if (prev.state() != ContractState.CURRENT) {
                throw new AppException(CommonErrorCode.INVALID_STATE,
                        "The previous contract is no longer current.");
            }
            jdbc.sql("""
                    update contracts
                    set state = 'SUPERSEDED', renewal_status = 'RENEWED', updated_at = :now, version = version + 1
                    where id = :id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("id", prev.id())
                    .update();
            audit.record(AuditEntry.business("contract.supersede", "Contract", prev.id(), prev.employeeId(),
                    new FieldChange("state", "CURRENT", "SUPERSEDED"),
                    new FieldChange("renewalStatus", prev.renewalStatus().name(), "RENEWED")));
        }

        try {
            jdbc.sql("""
                    update contracts
                    set state = 'CURRENT', updated_at = :now, version = version + 1
                    where id = :id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(ContractErrorCode.CONTRACT_OVERLAP);
        }

        audit.record(AuditEntry.business("contract.confirm", "Contract", id, contract.employeeId(),
                new FieldChange("state", "DRAFT", "CURRENT")));

        return get(id);
    }

    @Transactional
    public ContractResponse discard(UUID id) {
        ContractRow contract = findOrThrow(id);
        accessScope.requireNotSelf(contract.employeeId());
        if (contract.state() != ContractState.DRAFT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a draft contract can be discarded.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update contracts
                set state = 'DISCARDED', previous_contract_id = null, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();

        audit.record(AuditEntry.business("contract.discard", "Contract", id, contract.employeeId(),
                new FieldChange("state", "DRAFT", "DISCARDED")));
        return get(id);
    }

    @Transactional
    public ContractResponse updateRenewalStatus(UUID id, RenewalStatusRequest request) {
        ContractRow contract = findOrThrow(id);
        accessScope.requireNotSelf(contract.employeeId());
        if (contract.state() != ContractState.CURRENT) {
            throw new AppException(CommonErrorCode.INVALID_STATE,
                    "Renewal status can only be changed on a current contract.");
        }
        if (request.renewalStatus() != RenewalStatus.IN_REVIEW
                && request.renewalStatus() != RenewalStatus.NOT_RENEWED) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "Renewal status can only be set to IN_REVIEW or NOT_RENEWED.");
        }
        Instant now = clock.instant();
        int updated = jdbc.sql("""
                update contracts
                set renewal_status = :status, updated_at = :now, version = version + 1
                where id = :id and version = :version
                """)
                .param("status", request.renewalStatus().name())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", request.version())
                .update();
        if (updated == 0) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        audit.record(AuditEntry.business("contract.renewal-status", "Contract", id, contract.employeeId(),
                new FieldChange("renewalStatus", contract.renewalStatus().name(), request.renewalStatus().name())));
        return get(id);
    }

    @Transactional
    public ContractResponse end(UUID id, EndContractRequest request) {
        ContractRow contract = findOrThrow(id);
        accessScope.requireNotSelf(contract.employeeId());
        if (contract.state() != ContractState.CURRENT) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Only a current contract can be ended.");
        }
        if (request.endedOn().isBefore(contract.startDate())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "The end date cannot be before the start date.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update contracts
                set state = 'ENDED', end_date = :endedOn, end_reason = :reason, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("endedOn", request.endedOn())
                .param("reason", request.reason().strip())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
        audit.record(AuditEntry.business("contract.end", "Contract", id, contract.employeeId(),
                new FieldChange("state", "CURRENT", "ENDED"),
                new FieldChange("endDate",
                        contract.endDate() == null ? null : contract.endDate().toString(),
                        request.endedOn().toString())));
        return get(id);
    }

    @Transactional
    public ContractResponse attachFile(UUID id, MultipartFile file) {
        ContractRow contract = findOrThrow(id);
        if (!currentUser.has(Permissions.DOCUMENT_RESTRICTED)) {
            auditDeniedFileAccess(id, contract.employeeId(), "contract.file.upload");
            throw new AppException(CommonErrorCode.ACCESS_DENIED);
        }
        accessScope.requireNotSelf(contract.employeeId());
        if (contract.state() == ContractState.DISCARDED) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Cannot attach a file to a discarded contract.");
        }

        UUID docId;
        if (contract.documentId() == null) {
            DocumentRef stored = documentStore.store(new StoreDocumentCommand(
                    contract.employeeId(),
                    "Contract: " + contract.contractType(),
                    DocumentCategory.CONTRACT,
                    Classification.RESTRICTED,
                    false,
                    file));
            docId = stored.id();
            jdbc.sql("update contracts set document_id = :docId, updated_at = :now, version = version + 1 where id = :id")
                    .param("docId", docId)
                    .param("now", Timestamp.from(clock.instant()))
                    .param("id", id)
                    .update();
        } else {
            documentStore.addVersion(contract.documentId(), file);
            docId = contract.documentId();
            jdbc.sql("update contracts set updated_at = :now, version = version + 1 where id = :id")
                    .param("now", Timestamp.from(clock.instant()))
                    .param("id", id)
                    .update();
        }
        audit.record(AuditEntry.business("contract.file.upload", "Contract", id, contract.employeeId(),
                new FieldChange("documentId",
                        contract.documentId() == null ? null : contract.documentId().toString(),
                        docId.toString())));
        return get(id);
    }

    @Transactional
    public DocumentContent downloadFile(UUID id) {
        ContractRow contract = findOrThrow(id);
        if (!currentUser.has(Permissions.DOCUMENT_RESTRICTED)) {
            auditDeniedFileAccess(id, contract.employeeId(), "contract.file.open");
            throw new AppException(CommonErrorCode.ACCESS_DENIED);
        }
        if (contract.documentId() == null) {
            throw new ResourceNotFoundException();
        }
        audit.record(AuditEntry.business("contract.file.open", "Contract", id, contract.employeeId()));
        return documentStore.open(contract.documentId());
    }

    @Transactional(readOnly = true)
    public List<ContractResponse> expiring() {
        int leadDays = appSettings.getInt("contract.reminder-lead-days");
        LocalDate horizon = LocalDate.now(clock).plusDays(leadDays);
        List<ContractRow> rows = jdbc.sql(SELECT_COLUMNS + """
                from contracts c
                where c.state = 'CURRENT'
                  and c.end_date is not null
                  and c.end_date <= :horizon
                order by c.end_date asc, c.id asc
                """)
                .param("horizon", horizon)
                .query(this::mapRow)
                .list();
        return toResponses(rows);
    }

    private void auditDeniedFileAccess(UUID contractId, UUID employeeId, String action) {
        requiresNewTx.executeWithoutResult(status ->
                audit.record(new AuditEntry(AuditCategory.BUSINESS, action, "Contract", contractId, null,
                        employeeId, AuditOutcome.DENIED, List.of(), "MISSING_DOCUMENT_RESTRICTED")));
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (end != null && !start.isBefore(end)) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Start date must be before end date.");
        }
    }

    private ContractRow findOrThrow(UUID id) {
        return jdbc.sql(SELECT_COLUMNS + " from contracts c where c.id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private List<ContractResponse> toResponses(List<ContractRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> empIds = rows.stream().map(ContractRow::employeeId).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = loadDepartmentNames(employees.values().stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<UUID, String> posTitles = loadPositionTitles();
        boolean canSeeFile = currentUser.has(Permissions.DOCUMENT_RESTRICTED);
        LocalDate today = LocalDate.now(clock);

        List<UUID> ids = rows.stream().map(ContractRow::id).toList();
        Map<UUID, UUID> nextByPrev = new HashMap<>();
        jdbc.sql("select previous_contract_id, id from contracts where previous_contract_id in (:ids)")
                .param("ids", ids)
                .query((rs, i) -> {
                    nextByPrev.put(rs.getObject("previous_contract_id", UUID.class), rs.getObject("id", UUID.class));
                    return null;
                }).list();

        List<ContractResponse> out = new ArrayList<>(rows.size());
        for (ContractRow row : rows) {
            EmployeeRef emp = employees.get(row.employeeId());
            EmployeeSummary summary = emp == null
                    ? new EmployeeSummary(row.employeeId(), "", "", null, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(),
                            emp.departmentId() == null ? null : deptNames.get(emp.departmentId()),
                            emp.positionTitle());
            AppointmentRef appt = employmentLookup.getAppointment(row.appointmentId());
            String apptLabel = posTitles.getOrDefault(appt.positionId(), "Appointment");
            Ref apptRef = new Ref(appt.id(), apptLabel);

            boolean expired = row.endDate() != null && row.endDate().isBefore(today);
            Integer daysLeft = row.endDate() == null ? null : (int) ChronoUnit.DAYS.between(today, row.endDate());
            boolean filePresent = row.documentId() != null;
            FileInfo fileInfo = null;
            if (filePresent && canSeeFile) {
                DocumentRef doc = documentStore.get(row.documentId());
                fileInfo = new FileInfo(doc.id(), doc.fileName(), doc.contentType(), doc.sizeBytes(), doc.uploadedAt());
            }
            out.add(new ContractResponse(
                    row.id(), summary, apptRef, row.contractType(), row.startDate(), row.endDate(),
                    row.state(), row.renewalStatus(), expired, daysLeft,
                    row.previousContractId(), nextByPrev.get(row.id()),
                    filePresent, fileInfo, row.version()));
        }
        return out;
    }

    private Map<UUID, String> loadDepartmentNames(Set<UUID> deptIds) {
        if (deptIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select id, name from departments where id in (:ids)")
                .param("ids", deptIds)
                .query((rs, i) -> {
                    map.put(rs.getObject("id", UUID.class), rs.getString("name"));
                    return null;
                }).list();
        return map;
    }

    private Map<UUID, String> loadPositionTitles() {
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select id, title from positions")
                .query((rs, i) -> {
                    map.put(rs.getObject("id", UUID.class), rs.getString("title"));
                    return null;
                }).list();
        return map;
    }

    private static final String SELECT_COLUMNS = """
            select c.id, c.employee_id, c.appointment_id, c.contract_type, c.start_date, c.end_date,
                   c.state, c.renewal_status, c.previous_contract_id, c.document_id, c.end_reason, c.version
            """;

    private ContractRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new ContractRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getObject("appointment_id", UUID.class),
                rs.getString("contract_type"),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date") == null ? null : rs.getDate("end_date").toLocalDate(),
                ContractState.valueOf(rs.getString("state")),
                RenewalStatus.valueOf(rs.getString("renewal_status")),
                rs.getObject("previous_contract_id", UUID.class),
                rs.getObject("document_id", UUID.class),
                rs.getString("end_reason"),
                rs.getLong("version"));
    }

    private record ContractRow(
            UUID id,
            UUID employeeId,
            UUID appointmentId,
            String contractType,
            LocalDate startDate,
            LocalDate endDate,
            ContractState state,
            RenewalStatus renewalStatus,
            UUID previousContractId,
            UUID documentId,
            String endReason,
            long version) {
    }
}
