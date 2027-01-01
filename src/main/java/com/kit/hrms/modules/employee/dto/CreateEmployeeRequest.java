package com.kit.hrms.modules.employee.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateEmployeeRequest(
        @NotBlank @Size(max = 40) String staffNo,
        @NotBlank @Size(max = 160) String fullName,
        @Email @Size(max = 254) String workEmail,
        @Size(max = 500) String duplicateReason) {
}
