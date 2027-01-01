package com.kit.hrms.modules.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

public record UpdateUserRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,60}$") String username,
        @NotBlank @Email String email,
        UUID employeeId,
        @NotNull Long version) {
}
