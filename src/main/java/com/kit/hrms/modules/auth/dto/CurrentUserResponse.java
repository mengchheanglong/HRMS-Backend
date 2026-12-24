package com.kit.hrms.modules.auth.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import java.util.List;
import java.util.UUID;

public record CurrentUserResponse(UUID id, String username, String displayName, EmployeeSummary employee,
        List<String> roles, List<String> permissions, boolean employmentActive, boolean mustChangePassword) {
}
