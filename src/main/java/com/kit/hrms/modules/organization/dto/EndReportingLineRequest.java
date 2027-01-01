package com.kit.hrms.modules.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record EndReportingLineRequest(
        @NotNull LocalDate endedOn,
        @NotBlank @Size(max = 500) String reason) {
}
