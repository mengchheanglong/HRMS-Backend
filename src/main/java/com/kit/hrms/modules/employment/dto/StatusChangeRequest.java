package com.kit.hrms.modules.employment.dto;

import com.kit.hrms.modules.employee.api.EmployeeStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record StatusChangeRequest(
        @NotNull EmployeeStatus status,
        @NotNull LocalDate effectiveDate,
        @NotBlank @Size(max = 500) String reason,
        UUID appointmentId,
        @NotNull Long version) {
}
