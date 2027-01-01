package com.kit.hrms.modules.employee.dto;

import com.kit.hrms.common.response.Ref;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.RecordState;
import java.time.LocalDate;
import java.util.UUID;

public record EmployeeResponse(
        UUID id,
        String externalId,
        String staffNo,
        String fullName,
        String workEmail,
        RecordState recordState,
        EmployeeStatus status,
        LocalDate statusEffectiveFrom,
        Ref department,
        Ref position,
        Ref supervisor,
        boolean academicScheduling,
        boolean hasAccount,
        String privateProfileAccess,
        long revision,
        long version) {
}
