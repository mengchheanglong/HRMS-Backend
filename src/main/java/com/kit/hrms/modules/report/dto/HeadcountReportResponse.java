package com.kit.hrms.modules.report.dto;

import com.kit.hrms.common.response.Ref;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Headcount report response for HR officers and leadership viewers (FR-HRMS-24-01). */
public record HeadcountReportResponse(
        Map<String, Object> filters,
        Instant generatedAt,
        String label,
        List<HeadcountRow> rows,
        HeadcountTotals totals) {

    public static final String DEMO_LABEL = "Synthetic demonstration data";

    public record HeadcountRow(
            Ref department,
            String groupLabel,
            long active,
            Long inactive,
            Long separated,
            Long total) {
    }

    public record HeadcountTotals(
            Long active,
            String activeLabel,
            Long inactive,
            Long separated,
            Long total,
            boolean suppressed) {
    }
}
