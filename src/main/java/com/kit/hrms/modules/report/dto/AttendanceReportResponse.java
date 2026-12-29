package com.kit.hrms.modules.report.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Attendance report response for HR officers (per person) and leadership viewers (per unit) (FR-HRMS-24-02). */
public record AttendanceReportResponse(
        Map<String, Object> filters,
        Instant generatedAt,
        String label,
        List<AttendanceRow> rows,
        AttendanceTotals totals) {

    public record AttendanceRow(
            EmployeeSummary employee,
            Ref department,
            String groupLabel,
            int scheduledDays,
            int complete,
            int missingCheckOut,
            int noRecord,
            int onLeave,
            int unscheduled,
            int lateDays,
            int correctedDays,
            long workMinutes) {
    }

    public record AttendanceTotals(
            Integer scheduledDays,
            Integer complete,
            Integer missingCheckOut,
            Integer noRecord,
            Integer onLeave,
            Integer unscheduled,
            Integer lateDays,
            Integer correctedDays,
            Long workMinutes,
            boolean suppressed,
            String suppressedLabel) {
    }
}
