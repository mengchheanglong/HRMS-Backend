package com.kit.hrms.modules.employment.dto;

import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import java.time.LocalDate;
import java.util.List;

public record StatusChangePreview(
        EmployeeStatus from,
        EmployeeStatus to,
        boolean accessEnds,
        List<OpenMatterItem> openMatters) {

    public record OpenMatterItem(AttentionKind kind, LocalDate date, String linkPath) {
    }
}
