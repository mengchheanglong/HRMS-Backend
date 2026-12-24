package com.kit.hrms.modules.employment.api;

import java.time.LocalDate;
import java.util.UUID;

public record AppointmentRef(UUID id, UUID employeeId, UUID departmentId, UUID positionId,
        LocalDate startDate, LocalDate endDate, LocalDate probationEndDate, AppointmentState state) {
}
