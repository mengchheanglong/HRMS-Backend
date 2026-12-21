package com.kit.hrms.modules.benefit.api;

import java.time.LocalDate;
import java.util.UUID;

public record BenefitEnrollmentRef(UUID id, UUID employeeId, String benefitName, BenefitCategory category,
        LocalDate effectiveFrom, LocalDate effectiveTo, EnrollmentStatus status) {
}
