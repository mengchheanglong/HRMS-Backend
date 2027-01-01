package com.kit.hrms.modules.administration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateSettingRequest(@NotBlank String value, @NotNull Long version) {
}
