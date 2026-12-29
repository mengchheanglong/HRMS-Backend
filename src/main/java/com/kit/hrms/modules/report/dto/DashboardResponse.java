package com.kit.hrms.modules.report.dto;

import java.util.List;

/** Key counts for the HR / leadership start page (FR-HRMS-24-04). */
public record DashboardResponse(List<DashboardCount> counts) {

    public record DashboardCount(String kind, long count, String linkPath) {
    }
}
