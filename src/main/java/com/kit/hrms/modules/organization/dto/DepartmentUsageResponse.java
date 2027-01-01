package com.kit.hrms.modules.organization.dto;

public record DepartmentUsageResponse(
        long activeChildUnits,
        long currentAppointments,
        boolean canDeactivate) {
}
