package com.kit.hrms.modules.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record ReportingLineRequest(
        @NotNull UUID employeeId,
        @NotNull UUID supervisorEmployeeId,
        @NotNull LocalDate startedOn,
        @NotBlank @Size(max = 500) String reason) {
}
