package com.kit.hrms.modules.employment.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.employment.api.AppointmentState;
import java.time.LocalDate;
import java.util.UUID;

public record AppointmentResponse(
        UUID id,
        EmployeeSummary employee,
        String appointmentType,
        Ref position,
        Ref department,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate probationEndDate,
        AppointmentState state,
        String reason,
        long version) {
}
