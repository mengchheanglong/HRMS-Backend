package com.kit.hrms.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

public record UpdateRolesRequest(@NotNull Set<@NotBlank String> roles) {
}
