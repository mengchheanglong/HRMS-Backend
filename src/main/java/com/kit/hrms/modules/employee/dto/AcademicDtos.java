package com.kit.hrms.modules.employee.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FileInfo;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class AcademicDtos {

    private AcademicDtos() {
    }

    public enum LecturerRank {
        ASSISTANT_LECTURER, LECTURER, SENIOR_LECTURER,
        ASSISTANT_PROFESSOR, ASSOCIATE_PROFESSOR, PROFESSOR
    }

    public enum DegreeLevel { ASSOCIATE, BACHELOR, MASTER, DOCTORATE, OTHER }

    public record LecturerRankRequest(
            @NotNull LecturerRank rank,
            @NotBlank @Size(max = 40) String employmentType,
            @NotNull LocalDate effectiveFrom) {}

    public record LecturerRankResponse(
            UUID id,
            LecturerRank rank,
            String employmentType,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {}

    public record DegreeRequest(
            @NotNull DegreeLevel level,
            @NotBlank @Size(max = 160) String title,
            @NotBlank @Size(max = 160) String field,
            @NotBlank @Size(max = 160) String institution,
            @Min(1950) int graduationYear,
            boolean highest) {}

    public record DegreeResponse(
            UUID id,
            DegreeLevel level,
            String title,
            String field,
            String institution,
            int graduationYear,
            boolean highest) {}

    public record SubjectRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 160) String name,
            boolean active) {}

    public record SubjectResponse(UUID id, String code, String name, boolean active) {}

    public record ReplaceSubjectsRequest(@NotNull List<@NotNull UUID> subjectIds) {}

    public record CertificationRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 160) String issuer,
            @NotNull LocalDate issuedOn,
            LocalDate expiresOn) {}

    public record CertificationResponse(
            UUID id,
            String name,
            String issuer,
            LocalDate issuedOn,
            LocalDate expiresOn,
            FileInfo file) {}

    public record AcademicProfileResponse(
            UUID employeeId,
            List<LecturerRankResponse> ranks,
            List<DegreeResponse> degrees,
            List<SubjectResponse> subjects,
            List<CertificationResponse> certifications) {}

    public record LecturerQualificationItem(
            EmployeeSummary employee,
            LecturerRank currentRank,
            DegreeResponse highestDegree,
            List<SubjectResponse> subjects,
            List<CertificationResponse> certifications) {}
}
