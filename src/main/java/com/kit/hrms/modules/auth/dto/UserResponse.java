package com.kit.hrms.modules.auth.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.modules.auth.entity.UserStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String externalId,
        String username,
        String email,
        EmployeeSummary employee,
        List<String> roles,
        UserStatus status,
        Instant lockedUntil,
        Instant lastLoginAt,
        Long version) {
}
