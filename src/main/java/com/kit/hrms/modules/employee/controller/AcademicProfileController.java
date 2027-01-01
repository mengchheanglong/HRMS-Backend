package com.kit.hrms.modules.employee.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.modules.document.controller.DocumentController;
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
import com.kit.hrms.modules.employee.dto.AcademicDtos.ReplaceSubjectsRequest;
import com.kit.hrms.modules.employee.dto.AcademicDtos.SubjectRequest;
import com.kit.hrms.modules.employee.dto.AcademicDtos.SubjectResponse;
import com.kit.hrms.modules.employee.service.AcademicProfileService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class AcademicProfileController {

    private final AcademicProfileService service;

    public AcademicProfileController(AcademicProfileService service) {
        this.service = service;
    }

    @GetMapping("/employees/{id}/academic-profile")
    @PreAuthorize("hasAnyAuthority('employee:read:all', 'team:read')")
    public ApiResponse<AcademicProfileResponse> getProfile(@PathVariable UUID id) {
        return ApiResponse.of(service.getProfile(id));
    }

    @PostMapping("/employees/{id}/lecturer-ranks")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<LecturerRankResponse> addRank(@PathVariable UUID id,
            @RequestBody @Valid LecturerRankRequest request) {
        return ApiResponse.of(service.addRank(id, request));
    }

    @PostMapping("/employees/{id}/degrees")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<DegreeResponse> addDegree(@PathVariable UUID id, @RequestBody @Valid DegreeRequest request) {
        return ApiResponse.of(service.addDegree(id, request));
    }

    @PutMapping("/employees/{id}/degrees/{degreeId}")
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<DegreeResponse> updateDegree(@PathVariable UUID id, @PathVariable UUID degreeId,
            @RequestBody @Valid DegreeRequest request) {
        return ApiResponse.of(service.updateDegree(id, degreeId, request));
    }

    @DeleteMapping("/employees/{id}/degrees/{degreeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('employee:write')")
    public void deleteDegree(@PathVariable UUID id, @PathVariable UUID degreeId) {
        service.deleteDegree(id, degreeId);
    }

    @PutMapping("/employees/{id}/subjects")
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<List<SubjectResponse>> replaceSubjects(@PathVariable UUID id,
            @RequestBody @Valid ReplaceSubjectsRequest request) {
        return ApiResponse.of(service.replaceSubjects(id, request.subjectIds()));
    }

    @PostMapping(value = "/employees/{id}/certifications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<CertificationResponse> addCertification(
            @PathVariable UUID id,
            @RequestPart("data") @Valid CertificationRequest data,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ApiResponse.of(service.addCertification(id, data, file));
    }

    @PutMapping("/employees/{id}/certifications/{certificationId}")
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<CertificationResponse> updateCertification(@PathVariable UUID id,
            @PathVariable UUID certificationId, @RequestBody @Valid CertificationRequest request) {
        return ApiResponse.of(service.updateCertification(id, certificationId, request));
    }

    @GetMapping("/employees/{id}/certifications/{certificationId}/file")
    @PreAuthorize("hasAuthority('employee:read:all')")
    public ResponseEntity<InputStreamResource> downloadCertificationFile(@PathVariable UUID id,
            @PathVariable UUID certificationId) {
        return DocumentController.toAttachmentResponse(service.downloadCertificationFile(id, certificationId));
    }

    @DeleteMapping("/employees/{id}/certifications/{certificationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('employee:write')")
    public void deleteCertification(@PathVariable UUID id, @PathVariable UUID certificationId) {
        service.deleteCertification(id, certificationId);
    }

    @GetMapping("/subjects")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<SubjectResponse>> listSubjects(@RequestParam(required = false) Boolean active) {
        return ApiResponse.of(service.listSubjects(active));
    }

    @PostMapping("/subjects")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<SubjectResponse> createSubject(@RequestBody @Valid SubjectRequest request) {
        return ApiResponse.of(service.createSubject(request));
    }

    @PutMapping("/subjects/{id}")
    @PreAuthorize("hasAuthority('employee:write')")
    public ApiResponse<SubjectResponse> updateSubject(@PathVariable UUID id,
            @RequestBody @Valid SubjectRequest request) {
        return ApiResponse.of(service.updateSubject(id, request));
    }

    @GetMapping("/lecturer-qualifications")
    @PreAuthorize("hasAnyAuthority('employee:read:all', 'team:read')")
    public ApiResponse<List<LecturerQualificationItem>> searchQualifications(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) DegreeLevel degreeLevel,
            @RequestParam(required = false) LecturerRank rank,
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) LocalDate certificationExpiresBefore) {
        return ApiResponse.of(service.searchQualifications(departmentId, degreeLevel, rank, subjectId,
                certificationExpiresBefore));
    }
}
