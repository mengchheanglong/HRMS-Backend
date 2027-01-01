package com.kit.hrms.modules.employee.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.modules.document.api.Classification;
import com.kit.hrms.modules.document.api.DocumentCategory;
import com.kit.hrms.modules.document.api.DocumentContent;
import com.kit.hrms.modules.document.api.DocumentRef;
import com.kit.hrms.modules.document.api.DocumentStore;
import com.kit.hrms.modules.document.api.StoreDocumentCommand;
import com.kit.hrms.modules.employee.api.EmployeeFilter;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.dto.AcademicDtos.AcademicProfileResponse;
import com.kit.hrms.modules.employee.dto.AcademicDtos.CertificationRequest;
import com.kit.hrms.modules.employee.dto.AcademicDtos.CertificationResponse;
import com.kit.hrms.modules.employee.dto.AcademicDtos.DegreeLevel;
import com.kit.hrms.modules.employee.dto.AcademicDtos.DegreeRequest;
import com.kit.hrms.modules.employee.dto.AcademicDtos.DegreeResponse;
import com.kit.hrms.modules.employee.dto.AcademicDtos.LecturerQualificationItem;
import com.kit.hrms.modules.employee.dto.AcademicDtos.LecturerRank;
import com.kit.hrms.modules.employee.dto.AcademicDtos.LecturerRankRequest;
import com.kit.hrms.modules.employee.dto.AcademicDtos.LecturerRankResponse;
import com.kit.hrms.modules.employee.dto.AcademicDtos.SubjectRequest;
import com.kit.hrms.modules.employee.dto.AcademicDtos.SubjectResponse;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.Permissions;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Academic profiles (ACAD-01 to ACAD-04, kept extra #3). Never alters employee.revision. */
@Service
public class AcademicProfileService {

    private final JdbcClient jdbc;
    private final EmployeeLookup employeeLookup;
    private final DocumentStore documentStore;
    private final AccessScope accessScope;
    private final AuditRecorder audit;
    private final Clock clock;

    public AcademicProfileService(JdbcClient jdbc, EmployeeLookup employeeLookup, DocumentStore documentStore,
            AccessScope accessScope, AuditRecorder audit, Clock clock) {
        this.jdbc = jdbc;
        this.employeeLookup = employeeLookup;
        this.documentStore = documentStore;
        this.accessScope = accessScope;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AcademicProfileResponse getProfile(UUID employeeId) {
        employeeLookup.get(employeeId);
        accessScope.requireEmployee(employeeId, Permissions.EMPLOYEE_READ_ALL, Permissions.TEAM_READ);
        return buildProfile(employeeId);
    }

    @Transactional
    public LecturerRankResponse addRank(UUID employeeId, LecturerRankRequest request) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        Instant now = clock.instant();
        // Close previous open rank the day before effectiveFrom (Rule 2)
        jdbc.sql("""
                update academic_profiles
                set effective_to = :closeDate, updated_at = :now, version = version + 1
                where employee_id = :empId and effective_to is null and effective_from < :from
                """)
                .param("closeDate", request.effectiveFrom().minusDays(1))
                .param("now", Timestamp.from(now))
                .param("empId", employeeId)
                .param("from", request.effectiveFrom())
                .update();

        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into academic_profiles (id, employee_id, lecturer_rank, employment_type,
                    effective_from, created_at, updated_at, version)
                values (:id, :empId, :rank, :empType, :from, :now, :now, 0)
                """)
                .param("id", id)
                .param("empId", employeeId)
                .param("rank", request.rank().name())
                .param("empType", request.employmentType().strip())
                .param("from", request.effectiveFrom())
                .param("now", Timestamp.from(now))
                .update();

        audit.record(AuditEntry.business("employee.academic.rank", "AcademicProfile", id, employeeId,
                new FieldChange("lecturerRank", null, request.rank().name())));
        return new LecturerRankResponse(id, request.rank(), request.employmentType().strip(),
                request.effectiveFrom(), null);
    }

    @Transactional
    public DegreeResponse addDegree(UUID employeeId, DegreeRequest request) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        validateGraduationYear(request.graduationYear());
        Instant now = clock.instant();
        if (request.highest()) {
            jdbc.sql("update academic_degrees set is_highest = false, updated_at = :now where employee_id = :empId and is_highest = true")
                    .param("now", Timestamp.from(now)).param("empId", employeeId).update();
        }
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into academic_degrees (id, employee_id, level, title, field, institution,
                    graduation_year, is_highest, created_at, updated_at, version)
                values (:id, :empId, :level, :title, :field, :inst, :year, :highest, :now, :now, 0)
                """)
                .param("id", id).param("empId", employeeId)
                .param("level", request.level().name()).param("title", request.title().strip())
                .param("field", request.field().strip()).param("inst", request.institution().strip())
                .param("year", request.graduationYear()).param("highest", request.highest())
                .param("now", Timestamp.from(now)).update();
        return new DegreeResponse(id, request.level(), request.title().strip(), request.field().strip(),
                request.institution().strip(), request.graduationYear(), request.highest());
    }

    @Transactional
    public DegreeResponse updateDegree(UUID employeeId, UUID degreeId, DegreeRequest request) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        validateGraduationYear(request.graduationYear());
        Instant now = clock.instant();
        if (request.highest()) {
            jdbc.sql("update academic_degrees set is_highest = false, updated_at = :now where employee_id = :empId and is_highest = true and id <> :id")
                    .param("now", Timestamp.from(now)).param("empId", employeeId).param("id", degreeId).update();
        }
        int updated = jdbc.sql("""
                update academic_degrees
                set level = :level, title = :title, field = :field, institution = :inst,
                    graduation_year = :year, is_highest = :highest, updated_at = :now, version = version + 1
                where id = :id and employee_id = :empId
                """)
                .param("level", request.level().name()).param("title", request.title().strip())
                .param("field", request.field().strip()).param("inst", request.institution().strip())
                .param("year", request.graduationYear()).param("highest", request.highest())
                .param("now", Timestamp.from(now)).param("id", degreeId).param("empId", employeeId).update();
        if (updated == 0) throw new ResourceNotFoundException();
        return new DegreeResponse(degreeId, request.level(), request.title().strip(), request.field().strip(),
                request.institution().strip(), request.graduationYear(), request.highest());
    }

    @Transactional
    public void deleteDegree(UUID employeeId, UUID degreeId) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        int deleted = jdbc.sql("delete from academic_degrees where id = :id and employee_id = :empId")
                .param("id", degreeId).param("empId", employeeId).update();
        if (deleted == 0) throw new ResourceNotFoundException();
        audit.record(AuditEntry.business("employee.academic.degree.delete", "AcademicDegree", degreeId, employeeId));
    }

    @Transactional
    public List<SubjectResponse> replaceSubjects(UUID employeeId, List<UUID> subjectIds) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        jdbc.sql("delete from employee_subjects where employee_id = :empId").param("empId", employeeId).update();
        for (UUID sid : subjectIds.stream().distinct().toList()) {
            jdbc.sql("insert into employee_subjects (employee_id, subject_id) values (:empId, :sid)")
                    .param("empId", employeeId).param("sid", sid).update();
        }
        return loadEmployeeSubjects(employeeId);
    }

    @Transactional
    public CertificationResponse addCertification(UUID employeeId, CertificationRequest request, MultipartFile file) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        if (request.expiresOn() != null && request.expiresOn().isBefore(request.issuedOn())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Expiry date cannot be before issue date.");
        }
        UUID docId = null;
        if (file != null && !file.isEmpty()) {
            DocumentRef stored = documentStore.store(new StoreDocumentCommand(
                    employeeId, "Certificate: " + request.name().strip(),
                    DocumentCategory.CERTIFICATE, Classification.STANDARD, true, file));
            docId = stored.id();
        }
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.sql("""
                insert into certifications (id, employee_id, name, issuer, issued_on, expires_on,
                    document_id, created_at, updated_at, version)
                values (:id, :empId, :name, :issuer, :issued, :expires, :docId, :now, :now, 0)
                """)
                .param("id", id).param("empId", employeeId)
                .param("name", request.name().strip()).param("issuer", request.issuer().strip())
                .param("issued", request.issuedOn()).param("expires", request.expiresOn())
                .param("docId", docId).param("now", Timestamp.from(now)).update();
        return loadCertifications(employeeId).stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public CertificationResponse updateCertification(UUID employeeId, UUID certId, CertificationRequest request) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        if (request.expiresOn() != null && request.expiresOn().isBefore(request.issuedOn())) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Expiry date cannot be before issue date.");
        }
        int updated = jdbc.sql("""
                update certifications
                set name = :name, issuer = :issuer, issued_on = :issued, expires_on = :expires,
                    updated_at = :now, version = version + 1
                where id = :id and employee_id = :empId
                """)
                .param("name", request.name().strip()).param("issuer", request.issuer().strip())
                .param("issued", request.issuedOn()).param("expires", request.expiresOn())
                .param("now", Timestamp.from(clock.instant())).param("id", certId).param("empId", employeeId).update();
        if (updated == 0) throw new ResourceNotFoundException();
        return loadCertifications(employeeId).stream().filter(c -> c.id().equals(certId)).findFirst().orElseThrow();
    }

    @Transactional
    public DocumentContent downloadCertificationFile(UUID employeeId, UUID certId) {
        UUID docId = jdbc.sql("select document_id from certifications where id = :id and employee_id = :empId")
                .param("id", certId).param("empId", employeeId)
                .query(UUID.class).optional().orElseThrow(ResourceNotFoundException::new);
        if (docId == null) throw new ResourceNotFoundException();
        return documentStore.open(docId);
    }

    @Transactional
    public void deleteCertification(UUID employeeId, UUID certId) {
        employeeLookup.get(employeeId);
        accessScope.requireNotSelf(employeeId);
        int deleted = jdbc.sql("delete from certifications where id = :id and employee_id = :empId")
                .param("id", certId).param("empId", employeeId).update();
        if (deleted == 0) throw new ResourceNotFoundException();
        audit.record(AuditEntry.business("employee.academic.certification.delete", "Certification", certId, employeeId));
    }

    // ---- Subjects catalog ----

    @Transactional(readOnly = true)
    public List<SubjectResponse> listSubjects(Boolean active) {
        String sql = "select id, code, name, active from subjects"
                + (active != null ? " where active = :active" : "")
                + " order by code asc";
        var q = jdbc.sql(sql);
        if (active != null) q = q.param("active", active);
        return q.query((rs, i) -> new SubjectResponse(
                rs.getObject("id", UUID.class), rs.getString("code"),
                rs.getString("name"), rs.getBoolean("active"))).list();
    }

    @Transactional
    public SubjectResponse createSubject(SubjectRequest request) {
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        try {
            jdbc.sql("""
                    insert into subjects (id, code, name, active, created_at, updated_at, version)
                    values (:id, :code, :name, :active, :now, :now, 0)
                    """)
                    .param("id", id).param("code", request.code().strip().toUpperCase())
                    .param("name", request.name().strip()).param("active", request.active())
                    .param("now", Timestamp.from(now)).update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Subject code already exists.");
        }
        return new SubjectResponse(id, request.code().strip().toUpperCase(), request.name().strip(), request.active());
    }

    @Transactional
    public SubjectResponse updateSubject(UUID id, SubjectRequest request) {
        int updated;
        try {
            updated = jdbc.sql("""
                    update subjects set code = :code, name = :name, active = :active, updated_at = :now, version = version + 1
                    where id = :id
                    """)
                    .param("code", request.code().strip().toUpperCase())
                    .param("name", request.name().strip()).param("active", request.active())
                    .param("now", Timestamp.from(clock.instant())).param("id", id).update();
        } catch (DataIntegrityViolationException ex) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Subject code already exists.");
        }
        if (updated == 0) throw new ResourceNotFoundException();
        return new SubjectResponse(id, request.code().strip().toUpperCase(), request.name().strip(), request.active());
    }

    // ---- Lecturer qualifications search (ACAD-04) ----

    @Transactional(readOnly = true)
    public List<LecturerQualificationItem> searchQualifications(UUID departmentId, DegreeLevel degreeLevel,
            LecturerRank rank, UUID subjectId, LocalDate certificationExpiresBefore) {
        Optional<Set<UUID>> scoped = accessScope.visibleEmployeeIds(Permissions.EMPLOYEE_READ_ALL);
        if (scoped.isPresent() && scoped.get().isEmpty()) return List.of();

        List<EmployeeRef> candidates = employeeLookup.findRegistered(new EmployeeFilter(departmentId, null));
        if (scoped.isPresent()) {
            candidates = candidates.stream().filter(e -> scoped.get().contains(e.id())).toList();
        }
        Map<UUID, String> deptNames = loadDepartmentNames(candidates.stream()
                .map(EmployeeRef::departmentId).filter(Objects::nonNull).collect(Collectors.toSet()));

        List<LecturerQualificationItem> out = new ArrayList<>();
        for (EmployeeRef e : candidates) {
            AcademicProfileResponse p = buildProfile(e.id());
            if (p.ranks().isEmpty() && p.degrees().isEmpty() && p.subjects().isEmpty() && p.certifications().isEmpty()) {
                continue;
            }
            LecturerRank currentRank = p.ranks().stream()
                    .filter(r -> r.effectiveTo() == null)
                    .map(LecturerRankResponse::rank)
                    .findFirst()
                    .orElse(p.ranks().isEmpty() ? null : p.ranks().getFirst().rank());
            DegreeResponse highest = p.degrees().stream().filter(DegreeResponse::highest).findFirst()
                    .orElse(p.degrees().isEmpty() ? null : p.degrees().getFirst());

            if (rank != null && currentRank != rank) continue;
            if (degreeLevel != null && p.degrees().stream().noneMatch(d -> d.level() == degreeLevel)) continue;
            if (subjectId != null && p.subjects().stream().noneMatch(s -> s.id().equals(subjectId))) continue;
            if (certificationExpiresBefore != null && p.certifications().stream().noneMatch(
                    c -> c.expiresOn() != null && !c.expiresOn().isAfter(certificationExpiresBefore))) continue;

            EmployeeSummary sum = new EmployeeSummary(e.id(), e.staffNo(), e.fullName(),
                    e.departmentId() == null ? null : deptNames.get(e.departmentId()), e.positionTitle());
            out.add(new LecturerQualificationItem(sum, currentRank, highest, p.subjects(), p.certifications()));
        }
        out.sort(Comparator.comparing(i -> i.employee().fullName()));
        return out;
    }

    private AcademicProfileResponse buildProfile(UUID employeeId) {
        List<LecturerRankResponse> ranks = jdbc.sql("""
                select id, lecturer_rank, employment_type, effective_from, effective_to
                from academic_profiles where employee_id = :empId order by effective_from desc
                """).param("empId", employeeId)
                .query((rs, i) -> new LecturerRankResponse(
                        rs.getObject("id", UUID.class),
                        LecturerRank.valueOf(rs.getString("lecturer_rank")),
                        rs.getString("employment_type"),
                        rs.getDate("effective_from").toLocalDate(),
                        rs.getDate("effective_to") == null ? null : rs.getDate("effective_to").toLocalDate()))
                .list();

        List<DegreeResponse> degrees = jdbc.sql("""
                select id, level, title, field, institution, graduation_year, is_highest
                from academic_degrees where employee_id = :empId order by is_highest desc, graduation_year desc
                """).param("empId", employeeId)
                .query((rs, i) -> new DegreeResponse(
                        rs.getObject("id", UUID.class),
                        DegreeLevel.valueOf(rs.getString("level")),
                        rs.getString("title"), rs.getString("field"),
                        rs.getString("institution"), rs.getInt("graduation_year"),
                        rs.getBoolean("is_highest")))
                .list();

        return new AcademicProfileResponse(employeeId, ranks, degrees,
                loadEmployeeSubjects(employeeId), loadCertifications(employeeId));
    }

    private List<SubjectResponse> loadEmployeeSubjects(UUID employeeId) {
        return jdbc.sql("""
                select s.id, s.code, s.name, s.active
                from employee_subjects es join subjects s on s.id = es.subject_id
                where es.employee_id = :empId order by s.code asc
                """).param("empId", employeeId)
                .query((rs, i) -> new SubjectResponse(
                        rs.getObject("id", UUID.class), rs.getString("code"),
                        rs.getString("name"), rs.getBoolean("active")))
                .list();
    }

    private List<CertificationResponse> loadCertifications(UUID employeeId) {
        record CertRow(UUID id, String name, String issuer, LocalDate issued, LocalDate expires, UUID docId) {}
        List<CertRow> rows = jdbc.sql("""
                select id, name, issuer, issued_on, expires_on, document_id
                from certifications where employee_id = :empId order by expires_on asc nulls last, issued_on desc
                """).param("empId", employeeId)
                .query((rs, i) -> new CertRow(
                        rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("issuer"),
                        rs.getDate("issued_on").toLocalDate(),
                        rs.getDate("expires_on") == null ? null : rs.getDate("expires_on").toLocalDate(),
                        rs.getObject("document_id", UUID.class)))
                .list();
        return rows.stream().map(r -> {
            FileInfo fi = null;
            if (r.docId() != null) {
                DocumentRef ref = documentStore.get(r.docId());
                fi = new FileInfo(ref.id(), ref.fileName(), ref.contentType(), ref.sizeBytes(), ref.uploadedAt());
            }
            return new CertificationResponse(r.id(), r.name(), r.issuer(), r.issued(), r.expires(), fi);
        }).toList();
    }

    private void validateGraduationYear(int year) {
        int currentYear = LocalDate.now(clock).getYear();
        if (year < 1950 || year > currentYear) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                    "Graduation year must be between 1950 and " + currentYear + ".");
        }
    }

    private Map<UUID, String> loadDepartmentNames(Set<UUID> deptIds) {
        if (deptIds.isEmpty()) return Map.of();
        Map<UUID, String> map = new HashMap<>();
        jdbc.sql("select id, name from departments where id in (:ids)").param("ids", deptIds)
                .query((rs, i) -> { map.put(rs.getObject("id", UUID.class), rs.getString("name")); return null; }).list();
        return map;
    }
}
