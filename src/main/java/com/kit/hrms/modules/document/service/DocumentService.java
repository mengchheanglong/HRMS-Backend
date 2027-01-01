package com.kit.hrms.modules.document.service;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.common.storage.FileCategory;
import com.kit.hrms.common.storage.FileStorage;
import com.kit.hrms.common.storage.StoredFile;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.document.api.Classification;
import com.kit.hrms.modules.document.api.DocumentCategory;
import com.kit.hrms.modules.document.api.DocumentContent;
import com.kit.hrms.modules.document.api.DocumentRef;
import com.kit.hrms.modules.document.api.DocumentStore;
import com.kit.hrms.modules.document.api.StoreDocumentCommand;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentListResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentRequest;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentState;
import com.kit.hrms.modules.document.dto.DocumentDtos.DocumentVersionResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.MyDocumentResponse;
import com.kit.hrms.modules.document.dto.DocumentDtos.UpdateDocumentRequest;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DocumentService implements DocumentStore {

    private final JdbcClient jdbc;
    private final FileStorage fileStorage;
    private final EmployeeLookup employeeLookup;
    private final AppSettings appSettings;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final Clock clock;

    public DocumentService(JdbcClient jdbc, FileStorage fileStorage, EmployeeLookup employeeLookup,
            AppSettings appSettings, AccessScope accessScope, CurrentUser currentUser, AuditRecorder audit,
            Clock clock) {
        this.jdbc = jdbc;
        this.fileStorage = fileStorage;
        this.employeeLookup = employeeLookup;
        this.appSettings = appSettings;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public DocumentRef store(StoreDocumentCommand command) {
        employeeLookup.get(command.employeeId());
        if (command.category() == DocumentCategory.CONTRACT
                && (command.classification() != Classification.RESTRICTED || command.employeeVisible())) {
            throw new AppException(DocumentErrorCode.CLASSIFICATION_NOT_ALLOWED);
        }
        StoredFile stored = validateAndStoreFile(toFileCategory(command.category()), command.file());
        Instant now = clock.instant();
        UUID docId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID uploaderId = currentUser.userId();

        jdbc.sql("""
                insert into documents (id, employee_id, title, category, classification, employee_visible,
                    state, created_at, updated_at, version)
                values (:id, :employeeId, :title, :category, :classification, :visible,
                    'AVAILABLE', :now, :now, 0)
                """)
                .param("id", docId)
                .param("employeeId", command.employeeId())
                .param("title", command.title().strip())
                .param("category", command.category().name())
                .param("classification", command.classification().name())
                .param("visible", command.employeeVisible())
                .param("now", Timestamp.from(now))
                .update();

        insertVersion(versionId, docId, 1, stored, uploaderId, now);

        audit.record(AuditEntry.business("document.upload", "Document", docId, command.employeeId(),
                new FieldChange("category", null, command.category().name()),
                new FieldChange("classification", null, command.classification().name()),
                new FieldChange("employeeVisible", null, command.employeeVisible())));

        return new DocumentRef(docId, command.employeeId(), command.category(),
                stored.fileName(), stored.contentType(), stored.sizeBytes(), now);
    }

    @Override
    @Transactional
    public DocumentRef addVersion(UUID documentId, MultipartFile file) {
        DocumentRow doc = findDocOrThrow(documentId);
        StoredFile stored = validateAndStoreFile(toFileCategory(doc.category()), file);
        int nextNum = latestVersionNumber(documentId) + 1;
        Instant now = clock.instant();
        UUID versionId = UUID.randomUUID();
        insertVersion(versionId, documentId, nextNum, stored, currentUser.userId(), now);
        jdbc.sql("update documents set updated_at = :now, version = version + 1 where id = :id")
                .param("now", Timestamp.from(now))
                .param("id", documentId)
                .update();

        audit.record(AuditEntry.business("document.version", "Document", documentId, doc.employeeId(),
                new FieldChange("versionNumber", nextNum - 1, nextNum)));

        return new DocumentRef(doc.id(), doc.employeeId(), doc.category(),
                stored.fileName(), stored.contentType(), stored.sizeBytes(), now);
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRef get(UUID documentId) {
        DocumentRow doc = findDocOrThrow(documentId);
        VersionRow latest = findLatestVersionOrThrow(documentId);
        return new DocumentRef(doc.id(), doc.employeeId(), doc.category(),
                latest.fileName(), latest.contentType(), latest.sizeBytes(), latest.uploadedAt());
    }

    @Override
    @Transactional
    public DocumentContent open(UUID documentId) {
        DocumentRow doc = findDocOrThrow(documentId);
        VersionRow latest = findLatestVersionOrThrow(documentId);
        if (doc.classification() == Classification.RESTRICTED || doc.category() == DocumentCategory.CONTRACT) {
            audit.record(AuditEntry.business("document.open", "Document", documentId, doc.employeeId(),
                    new FieldChange("versionNumber", null, latest.versionNumber())));
        }
        return new DocumentContent(latest.fileName(), latest.contentType(), latest.sizeBytes(),
                fileStorage.open(latest.storageKey()));
    }

    @Transactional(readOnly = true)
    public DocumentListResponse listForEmployee(UUID employeeId, DocumentCategory category, DocumentState state) {
        employeeLookup.get(employeeId);
        boolean hasRestricted = currentUser.has(Permissions.DOCUMENT_RESTRICTED);
        boolean hasContract = currentUser.has(Permissions.CONTRACT_MANAGE);

        StringBuilder sql = new StringBuilder("""
                select id, employee_id, title, category, classification, employee_visible,
                       state, withdraw_reason, created_at, updated_at, version
                from documents
                where employee_id = :employeeId
                """);
        if (!hasRestricted) {
            sql.append(" and classification = 'STANDARD'");
        }
        if (!(hasRestricted && hasContract)) {
            sql.append(" and category <> 'CONTRACT'");
        }
        if (category != null) {
            sql.append(" and category = :category");
        }
        if (state != null) {
            sql.append(" and state = :state");
        }
        sql.append(" order by updated_at desc, id desc");

        var query = jdbc.sql(sql.toString()).param("employeeId", employeeId);
        if (category != null) {
            query = query.param("category", category.name());
        }
        if (state != null) {
            query = query.param("state", state.name());
        }
        List<DocumentRow> rows = query.query(this::mapDoc).list();
        List<DocumentResponse> responses = rows.stream().map(this::toResponse).toList();
        return new DocumentListResponse(responses, !hasRestricted);
    }

    @Transactional
    public DocumentResponse uploadForEmployee(UUID employeeId, DocumentRequest request, MultipartFile file) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        if (request.category() == DocumentCategory.CONTRACT) {
            throw new AppException(DocumentErrorCode.CLASSIFICATION_NOT_ALLOWED,
                    "Contract files can only be uploaded through the contract record.");
        }
        if (request.classification() == Classification.RESTRICTED
                && !currentUser.has(Permissions.DOCUMENT_RESTRICTED)) {
            throw new AppException(CommonErrorCode.ACCESS_DENIED);
        }
        DocumentRef ref = store(new StoreDocumentCommand(
                employeeId, request.title(), request.category(), request.classification(),
                request.employeeVisible(), file));
        return toResponse(findDocOrThrow(ref.id()));
    }

    @Transactional(readOnly = true)
    public DocumentResponse getForHr(UUID documentId) {
        DocumentRow doc = findDocOrThrow(documentId);
        requireHrAccess(doc);
        return toResponse(doc);
    }

    @Transactional
    public DocumentResponse update(UUID documentId, UpdateDocumentRequest request) {
        DocumentRow doc = findDocOrThrow(documentId);
        requireHrAccess(doc);
        accessScope.requireNotSelf(doc.employeeId());

        if (doc.category() == DocumentCategory.CONTRACT) {
            if (request.category() != DocumentCategory.CONTRACT
                    || request.classification() != Classification.RESTRICTED
                    || request.employeeVisible()) {
                throw new AppException(DocumentErrorCode.CLASSIFICATION_NOT_ALLOWED);
            }
        } else if (request.category() == DocumentCategory.CONTRACT) {
            throw new AppException(DocumentErrorCode.CLASSIFICATION_NOT_ALLOWED);
        }

        if (doc.classification() != request.classification()) {
            if (!currentUser.has(Permissions.DOCUMENT_RESTRICTED)) {
                throw new AppException(CommonErrorCode.ACCESS_DENIED);
            }
            if (doc.classification() == Classification.RESTRICTED
                    && request.classification() == Classification.STANDARD
                    && (request.reason() == null || request.reason().isBlank())) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                        "A reason is required when lowering classification from RESTRICTED to STANDARD.");
            }
        }

        Instant now = clock.instant();
        int updated = jdbc.sql("""
                update documents
                set title = :title, category = :category, classification = :classification,
                    employee_visible = :visible, updated_at = :now, version = version + 1
                where id = :id and version = :version
                """)
                .param("title", request.title().strip())
                .param("category", request.category().name())
                .param("classification", request.classification().name())
                .param("visible", request.employeeVisible())
                .param("now", Timestamp.from(now))
                .param("id", documentId)
                .param("version", request.version())
                .update();
        if (updated == 0) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }

        List<FieldChange> changes = new ArrayList<>();
        if (!Objects.equals(doc.title(), request.title().strip())) {
            changes.add(new FieldChange("title", doc.title(), request.title().strip()));
        }
        if (doc.category() != request.category()) {
            changes.add(new FieldChange("category", doc.category().name(), request.category().name()));
        }
        if (doc.classification() != request.classification()) {
            changes.add(new FieldChange("classification", doc.classification().name(), request.classification().name()));
        }
        if (doc.employeeVisible() != request.employeeVisible()) {
            changes.add(new FieldChange("employeeVisible", doc.employeeVisible(), request.employeeVisible()));
        }
        audit.record(new AuditEntry(AuditCategory.BUSINESS, "document.update", "Document", documentId, null,
                doc.employeeId(), AuditOutcome.SUCCESS, changes, null));

        return toResponse(findDocOrThrow(documentId));
    }

    @Transactional
    public DocumentResponse addVersionForHr(UUID documentId, MultipartFile file) {
        DocumentRow doc = findDocOrThrow(documentId);
        requireHrAccess(doc);
        accessScope.requireNotSelf(doc.employeeId());
        if (doc.state() == DocumentState.WITHDRAWN) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "Cannot add a version to a withdrawn document.");
        }
        addVersion(documentId, file);
        return toResponse(findDocOrThrow(documentId));
    }

    @Transactional
    public DocumentResponse withdraw(UUID documentId, String reason) {
        DocumentRow doc = findDocOrThrow(documentId);
        requireHrAccess(doc);
        accessScope.requireNotSelf(doc.employeeId());
        if (doc.state() == DocumentState.WITHDRAWN) {
            throw new AppException(CommonErrorCode.INVALID_STATE, "This document is already withdrawn.");
        }
        Instant now = clock.instant();
        jdbc.sql("""
                update documents
                set state = 'WITHDRAWN', withdraw_reason = :reason, updated_at = :now, version = version + 1
                where id = :id
                """)
                .param("reason", reason.strip())
                .param("now", Timestamp.from(now))
                .param("id", documentId)
                .update();

        audit.record(AuditEntry.business("document.withdraw", "Document", documentId, doc.employeeId(),
                new FieldChange("state", "AVAILABLE", "WITHDRAWN")));

        return toResponse(findDocOrThrow(documentId));
    }

    @Transactional
    public DocumentContent downloadVersionForHr(UUID documentId, int versionNumber) {
        DocumentRow doc = findDocOrThrow(documentId);
        requireHrAccess(doc);
        VersionRow ver = jdbc.sql("""
                select id, document_id, version_number, storage_key, file_name, content_type,
                       size_bytes, uploaded_by, uploaded_at
                from document_versions
                where document_id = :docId and version_number = :num
                """)
                .param("docId", documentId)
                .param("num", versionNumber)
                .query(this::mapVersion)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        if (doc.classification() == Classification.RESTRICTED || doc.category() == DocumentCategory.CONTRACT) {
            audit.record(AuditEntry.business("document.open", "Document", documentId, doc.employeeId(),
                    new FieldChange("versionNumber", null, versionNumber)));
        }
        return new DocumentContent(ver.fileName(), ver.contentType(), ver.sizeBytes(),
                fileStorage.open(ver.storageKey()));
    }

    @Transactional(readOnly = true)
    public List<MyDocumentResponse> listMine() {
        UUID employeeId = currentUser.employeeId();
        List<DocumentRow> rows = jdbc.sql("""
                select id, employee_id, title, category, classification, employee_visible,
                       state, withdraw_reason, created_at, updated_at, version
                from documents
                where employee_id = :employeeId
                  and state = 'AVAILABLE'
                  and employee_visible = true
                  and category <> 'CONTRACT'
                order by updated_at desc, id desc
                """)
                .param("employeeId", employeeId)
                .query(this::mapDoc)
                .list();

        List<MyDocumentResponse> out = new ArrayList<>();
        for (DocumentRow doc : rows) {
            VersionRow latest = findLatestVersionOrThrow(doc.id());
            out.add(new MyDocumentResponse(doc.id(), doc.title(), doc.category(), toFileInfo(latest)));
        }
        return out;
    }

    @Transactional
    public DocumentContent downloadMine(UUID documentId) {
        UUID employeeId = currentUser.employeeId();
        DocumentRow doc = jdbc.sql("""
                select id, employee_id, title, category, classification, employee_visible,
                       state, withdraw_reason, created_at, updated_at, version
                from documents
                where id = :id
                  and employee_id = :employeeId
                  and state = 'AVAILABLE'
                  and employee_visible = true
                  and category <> 'CONTRACT'
                """)
                .param("id", documentId)
                .param("employeeId", employeeId)
                .query(this::mapDoc)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        VersionRow latest = findLatestVersionOrThrow(doc.id());
        if (doc.classification() == Classification.RESTRICTED) {
            audit.record(AuditEntry.business("document.open", "Document", documentId, doc.employeeId(),
                    new FieldChange("versionNumber", null, latest.versionNumber())));
        }
        return new DocumentContent(latest.fileName(), latest.contentType(), latest.sizeBytes(),
                fileStorage.open(latest.storageKey()));
    }

    private void requireHrAccess(DocumentRow doc) {
        if (doc.classification() == Classification.RESTRICTED && !currentUser.has(Permissions.DOCUMENT_RESTRICTED)) {
            throw new ResourceNotFoundException();
        }
        if (doc.category() == DocumentCategory.CONTRACT
                && !(currentUser.has(Permissions.DOCUMENT_RESTRICTED) && currentUser.has(Permissions.CONTRACT_MANAGE))) {
            throw new ResourceNotFoundException();
        }
    }

    private StoredFile validateAndStoreFile(FileCategory category, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(DocumentErrorCode.FILE_EMPTY);
        }
        long maxMb = appSettings.getInt("file.max-size-mb");
        long maxBytes = Math.min(FileCategory.MAX_BYTES, maxMb * 1024L * 1024L);
        if (file.getSize() > maxBytes) {
            throw new AppException(CommonErrorCode.FILE_TOO_LARGE);
        }
        return fileStorage.store(category, file);
    }

    private FileCategory toFileCategory(DocumentCategory category) {
        return switch (category) {
            case CONTRACT -> FileCategory.CONTRACT;
            case HR_RESPONSE -> FileCategory.REQUESTED_DOCUMENT;
            case QUALIFICATION, CERTIFICATE, EMPLOYMENT -> FileCategory.STAFF_DOCUMENT;
        };
    }

    private void insertVersion(UUID versionId, UUID docId, int versionNumber, StoredFile stored, UUID uploaderId,
            Instant now) {
        jdbc.sql("""
                insert into document_versions (id, document_id, version_number, storage_key, file_name,
                    content_type, size_bytes, sha256, uploaded_by, uploaded_at)
                values (:id, :docId, :num, :key, :name, :type, :size, :sha256, :uploader, :now)
                """)
                .param("id", versionId)
                .param("docId", docId)
                .param("num", versionNumber)
                .param("key", stored.storageKey())
                .param("name", stored.fileName())
                .param("type", stored.contentType())
                .param("size", stored.sizeBytes())
                .param("sha256", stored.sha256())
                .param("uploader", uploaderId)
                .param("now", Timestamp.from(now))
                .update();
    }

    private DocumentRow findDocOrThrow(UUID documentId) {
        return jdbc.sql("""
                select id, employee_id, title, category, classification, employee_visible,
                       state, withdraw_reason, created_at, updated_at, version
                from documents where id = :id
                """)
                .param("id", documentId)
                .query(this::mapDoc)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private int latestVersionNumber(UUID documentId) {
        Integer max = jdbc.sql("select max(version_number) from document_versions where document_id = :id")
                .param("id", documentId)
                .query(Integer.class)
                .single();
        return max == null ? 0 : max;
    }

    private VersionRow findLatestVersionOrThrow(UUID documentId) {
        return jdbc.sql("""
                select id, document_id, version_number, storage_key, file_name, content_type,
                       size_bytes, uploaded_by, uploaded_at
                from document_versions
                where document_id = :docId
                order by version_number desc
                limit 1
                """)
                .param("docId", documentId)
                .query(this::mapVersion)
                .optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    private DocumentResponse toResponse(DocumentRow doc) {
        List<VersionRow> versions = jdbc.sql("""
                select id, document_id, version_number, storage_key, file_name, content_type,
                       size_bytes, uploaded_by, uploaded_at
                from document_versions
                where document_id = :docId
                order by version_number desc
                """)
                .param("docId", doc.id())
                .query(this::mapVersion)
                .list();

        FileInfo current = versions.isEmpty() ? null : toFileInfo(versions.getFirst());
        List<DocumentVersionResponse> versionResponses = versions.stream()
                .map(v -> new DocumentVersionResponse(v.versionNumber(), toFileInfo(v), v.uploadedBy(), v.uploadedAt()))
                .toList();
        return new DocumentResponse(doc.id(), doc.employeeId(), doc.title(), doc.category(), doc.classification(),
                doc.employeeVisible(), doc.state(), doc.withdrawReason(), current, versionResponses, doc.version());
    }

    private FileInfo toFileInfo(VersionRow v) {
        return new FileInfo(v.id(), v.fileName(), v.contentType(), v.sizeBytes(), v.uploadedAt());
    }

    private DocumentRow mapDoc(ResultSet rs, int rowNum) throws SQLException {
        return new DocumentRow(
                rs.getObject("id", UUID.class),
                rs.getObject("employee_id", UUID.class),
                rs.getString("title"),
                DocumentCategory.valueOf(rs.getString("category")),
                Classification.valueOf(rs.getString("classification")),
                rs.getBoolean("employee_visible"),
                DocumentState.valueOf(rs.getString("state")),
                rs.getString("withdraw_reason"),
                rs.getLong("version"));
    }

    private VersionRow mapVersion(ResultSet rs, int rowNum) throws SQLException {
        return new VersionRow(
                rs.getObject("id", UUID.class),
                rs.getObject("document_id", UUID.class),
                rs.getInt("version_number"),
                rs.getString("storage_key"),
                rs.getString("file_name"),
                rs.getString("content_type"),
                rs.getLong("size_bytes"),
                rs.getObject("uploaded_by", UUID.class),
                rs.getTimestamp("uploaded_at").toInstant());
    }

    private record DocumentRow(
            UUID id,
            UUID employeeId,
            String title,
            DocumentCategory category,
            Classification classification,
            boolean employeeVisible,
            DocumentState state,
            String withdrawReason,
            long version) {
    }

    private record VersionRow(
            UUID id,
            UUID documentId,
            int versionNumber,
            String storageKey,
            String fileName,
            String contentType,
            long sizeBytes,
            UUID uploadedBy,
            Instant uploadedAt) {
    }
}
