package com.kit.hrms.modules.employee.api;

import java.time.LocalDate;
import java.util.UUID;

/** @param status null for a draft */
public record EmployeeRef(UUID id, String staffNo, String fullName, String workEmail,
        RecordState recordState, EmployeeStatus status, LocalDate statusEffectiveDate,
        UUID departmentId, String positionTitle, boolean academicScheduling, long revision) {
}
