package com.kit.hrms.modules.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

public record CreateUserRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{3,60}") String username,
        @NotBlank @Email @Size(max = 160) String email, UUID employeeId,
        @NotEmpty Set<@NotBlank String> roles) {
}
