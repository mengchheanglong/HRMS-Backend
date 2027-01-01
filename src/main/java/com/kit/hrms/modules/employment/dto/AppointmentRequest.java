package com.kit.hrms.modules.employment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record AppointmentRequest(
        @NotNull UUID employeeId,
        @NotBlank String appointmentType,
        @NotNull UUID positionId,
        UUID departmentId,
        @NotNull LocalDate startDate,
        LocalDate endDate,
        LocalDate probationEndDate,
        @Size(max = 500) String reason,
        Long version) {
}
