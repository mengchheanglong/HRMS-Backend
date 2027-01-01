package com.kit.hrms.modules.employee.dto;

import jakarta.validation.constraints.Size;

public record PrivateProfileDto(
        @Size(max = 500) String privateContact,
        @Size(max = 500) String internalNote,
        Long version) {
}
