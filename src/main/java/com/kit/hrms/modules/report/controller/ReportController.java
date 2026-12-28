package com.kit.hrms.modules.report.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.report.dto.AttentionItemResponse;
import com.kit.hrms.modules.report.dto.DashboardResponse;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse;
import com.kit.hrms.modules.report.service.DashboardReportService;
import com.kit.hrms.modules.report.service.HeadcountReportService;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard, headcount report, attention list, and CSV exports (HRMS24). */
@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "report")
public class ReportController {

    private static final MediaType TEXT_CSV_UTF8 = MediaType.parseMediaType("text/csv; charset=utf-8");

    private final HeadcountReportService headcountService;
    private final DashboardReportService dashboardService;

    public ReportController(HeadcountReportService headcountService, DashboardReportService dashboardService) {
        this.headcountService = headcountService;
        this.dashboardService = dashboardService;
    }

    @GetMapping("/headcount")
    @PreAuthorize("hasAnyAuthority('" + Permissions.REPORT_HR + "', '" + Permissions.REPORT_AGGREGATE + "')")
    @Operation(summary = "FR-HRMS-24-01 Headcount report by unit and status")
    public ApiResponse<HeadcountReportResponse> headcount(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) EmployeeStatus status) {
        return ApiResponse.of(headcountService.headcount(departmentId, status));
    }

    @GetMapping("/headcount/export")
    @PreAuthorize("hasAnyAuthority('" + Permissions.REPORT_HR + "', '" + Permissions.REPORT_AGGREGATE + "')")
    @Operation(summary = "FR-HRMS-24-05 Export headcount report as CSV")
    public ResponseEntity<byte[]> exportHeadcount(
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) EmployeeStatus status) {
        byte[] csv = headcountService.exportHeadcountCsv(departmentId, status);
        return ResponseEntity.ok()
                .contentType(TEXT_CSV_UTF8)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("headcount-report.csv").build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv);
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyAuthority('" + Permissions.REPORT_HR + "', '" + Permissions.REPORT_AGGREGATE + "')")
    @Operation(summary = "FR-HRMS-24-04 HR and leadership dashboard counts")
    public ApiResponse<DashboardResponse> dashboard() {
        return ApiResponse.of(dashboardService.dashboard());
    }

    @GetMapping("/attention")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_HR + "')")
    @Operation(summary = "FR-HRMS-24-04 Matters requiring HR attention")
    public ApiResponse<List<AttentionItemResponse>> attention(@RequestParam(required = false) AttentionKind kind) {
        return ApiResponse.of(dashboardService.attention(kind));
    }
}
