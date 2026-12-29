package com.kit.hrms.modules.report.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.utils.CsvWriter;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse.HeadcountRow;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse.HeadcountTotals;
import com.kit.hrms.modules.report.entity.ReportErrorCode;
import com.kit.hrms.modules.report.service.SmallGroupSuppressor.SuppressedHeadcount;
import com.kit.hrms.modules.report.service.SmallGroupSuppressor.UnitCount;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Headcount report and audited CSV export (FR-HRMS-24-01, FR-HRMS-24-05). */
@Service
public class HeadcountReportService {

    private static final String SETTING_SMALL_GROUP = "report.small-group-minimum";
    private static final String SETTING_EXPORT_MAX_ROWS = "report.export-max-rows";
    private static final String NO_UNIT_LABEL = "No unit";

    private final JdbcClient jdbc;
    private final AppSettings appSettings;
    private final AuditRecorder auditRecorder;
    private final CurrentUser currentUser;
    private final Clock clock;

    public HeadcountReportService(JdbcClient jdbc, AppSettings appSettings, AuditRecorder auditRecorder,
            CurrentUser currentUser, Clock clock) {
        this.jdbc = jdbc;
        this.appSettings = appSettings;
        this.auditRecorder = auditRecorder;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public HeadcountReportResponse headcount(UUID departmentId, EmployeeStatus status) {
        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        UUID effectiveDept = hrView ? departmentId : null;
        EmployeeStatus effectiveStatus = hrView ? status : null;

        List<RawHeadcountRow> raw = jdbc.sql("""
                select department_id, department_name, active_count, inactive_count, separated_count, total_count
                from rpt_headcount
                where (cast(:departmentId as uuid) is null or department_id = :departmentId)
                order by coalesce(department_name, '~~~') asc
                """)
                .param("departmentId", effectiveDept)
                .query((rs, rowNum) -> new RawHeadcountRow(
                        rs.getObject("department_id", UUID.class),
                        rs.getString("department_name"),
                        rs.getLong("active_count"),
                        rs.getLong("inactive_count"),
                        rs.getLong("separated_count"),
                        rs.getLong("total_count")))
                .list();

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("departmentId", effectiveDept);
        filters.put("status", effectiveStatus);

        if (!hrView) {
            return buildLeadershipReport(raw, filters);
        }
        return buildHrReport(raw, effectiveStatus, filters);
    }

    @Transactional
    public byte[] exportHeadcountCsv(UUID departmentId, EmployeeStatus status) {
        HeadcountReportResponse report = headcount(departmentId, status);
        int maxRows = appSettings.getInt(SETTING_EXPORT_MAX_ROWS);
        if (report.rows().size() > maxRows) {
            throw new AppException(ReportErrorCode.EXPORT_TOO_LARGE,
                    "Export exceeds the maximum of " + maxRows + " rows.");
        }

        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        CsvWriter csv = new CsvWriter();
        if (hrView) {
            csv.row("Unit", "Active", "Inactive", "Separated", "Total");
            for (HeadcountRow row : report.rows()) {
                csv.row(row.groupLabel(), row.active(), row.inactive(), row.separated(), row.total());
            }
            HeadcountTotals t = report.totals();
            csv.row("Total", t.active(), t.inactive(), t.separated(), t.total());
        } else {
            csv.row("Unit", "Active");
            for (HeadcountRow row : report.rows()) {
                csv.row(row.groupLabel(), row.active());
            }
            csv.row("Total", report.totals().suppressed() ? report.totals().activeLabel() : report.totals().active());
        }

        auditRecorder.record(AuditEntry.business(
                "report.exported",
                "HEADCOUNT_REPORT",
                UUID.randomUUID(),
                null,
                new FieldChange("view", null, hrView ? "HR" : "AGGREGATE"),
                new FieldChange("rowCount", null, report.rows().size())));

        return csv.toBytes();
    }

    private HeadcountReportResponse buildHrReport(List<RawHeadcountRow> raw, EmployeeStatus statusFilter,
            Map<String, Object> filters) {
        long sumActive = 0L;
        long sumInactive = 0L;
        long sumSeparated = 0L;
        long sumTotal = 0L;

        List<HeadcountRow> rows = new java.util.ArrayList<>();
        for (RawHeadcountRow r : raw) {
            long active = (statusFilter == null || statusFilter == EmployeeStatus.ACTIVE) ? r.active() : 0L;
            long inactive = (statusFilter == null || statusFilter == EmployeeStatus.INACTIVE) ? r.inactive() : 0L;
            long separated = (statusFilter == null || statusFilter == EmployeeStatus.SEPARATED) ? r.separated() : 0L;
            long total = active + inactive + separated;
            if (statusFilter != null && total == 0) {
                continue;
            }
            Ref dept = r.departmentId() == null ? null : new Ref(r.departmentId(), r.departmentName());
            String label = r.departmentName() == null ? NO_UNIT_LABEL : r.departmentName();
            rows.add(new HeadcountRow(dept, label, active, inactive, separated, total));
            sumActive += active;
            sumInactive += inactive;
            sumSeparated += separated;
            sumTotal += total;
        }

        HeadcountTotals totals = new HeadcountTotals(
                sumActive, Long.toString(sumActive), sumInactive, sumSeparated, sumTotal, false);
        return new HeadcountReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                List.copyOf(rows), totals);
    }

    private HeadcountReportResponse buildLeadershipReport(List<RawHeadcountRow> raw, Map<String, Object> filters) {
        long sumActive = 0L;
        long sumInactive = 0L;
        long sumSeparated = 0L;
        long sumTotal = 0L;

        List<UnitCount> activeUnits = new java.util.ArrayList<>();
        for (RawHeadcountRow r : raw) {
            sumActive += r.active();
            sumInactive += r.inactive();
            sumSeparated += r.separated();
            sumTotal += r.total();
            Ref dept = r.departmentId() == null ? null : new Ref(r.departmentId(), r.departmentName());
            String label = r.departmentName() == null ? NO_UNIT_LABEL : r.departmentName();
            activeUnits.add(new UnitCount(dept, label, r.active()));
        }

        int minGroup = appSettings.getInt(SETTING_SMALL_GROUP);
        SuppressedHeadcount suppressed = SmallGroupSuppressor.suppressHeadcount(
                activeUnits, sumActive, sumInactive, sumSeparated, sumTotal, minGroup);

        return new HeadcountReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                suppressed.rows(), suppressed.totals());
    }

    private record RawHeadcountRow(
            UUID departmentId,
            String departmentName,
            long active,
            long inactive,
            long separated,
            long total) {
    }
}
