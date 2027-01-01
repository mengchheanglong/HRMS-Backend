package com.kit.hrms.modules.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PositionRequest(
        @NotBlank @Size(max = 40) String code,
        @NotBlank @Size(max = 160) String title,
        Long version) {
}
