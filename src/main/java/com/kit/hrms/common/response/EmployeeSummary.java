package com.kit.hrms.common.response;

import java.util.UUID;

public record EmployeeSummary(UUID id, String staffNo, String fullName, String departmentName, String positionTitle) {
}
