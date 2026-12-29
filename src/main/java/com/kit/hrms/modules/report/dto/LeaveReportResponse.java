package com.kit.hrms.modules.report.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Leave report response for HR officers (per person and type) and leadership viewers (days per unit) (FR-HRMS-24-03).
 * Leave quantities are formatted as two-decimal strings in JSON per docs/api-conventions.md.
 */
public record LeaveReportResponse(
        Map<String, Object> filters,
        Instant generatedAt,
        String label,
        List<LeaveRow> rows,
        LeaveTotals totals) {

    public record LeaveRow(
            EmployeeSummary employee,
            Ref department,
            String groupLabel,
            String leaveType,
            String used,
            int cancelledRequests) {
    }

    public record LeaveTotals(
            String used,
            Integer cancelledRequests,
            boolean suppressed,
            String suppressedLabel) {
    }
}
