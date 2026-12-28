package com.kit.hrms.modules.report.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.workflow.AttentionKind;
import java.time.LocalDate;

/** One matter needing HR attention (FR-HRMS-24-04). */
public record AttentionItemResponse(
        AttentionKind kind,
        EmployeeSummary employee,
        LocalDate date,
        Long daysLeft,
        String linkPath) {
}
