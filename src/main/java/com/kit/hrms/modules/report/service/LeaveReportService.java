package com.kit.hrms.modules.report.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.utils.CsvWriter;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.leave.api.LeaveFigure;
import com.kit.hrms.modules.leave.api.LeaveFigureFilter;
import com.kit.hrms.modules.leave.api.LeaveFigures;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse;
import com.kit.hrms.modules.report.dto.LeaveReportResponse;
import com.kit.hrms.modules.report.dto.LeaveReportResponse.LeaveRow;
import com.kit.hrms.modules.report.dto.LeaveReportResponse.LeaveTotals;
import com.kit.hrms.modules.report.entity.ReportErrorCode;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leave report and audited CSV export (FR-HRMS-24-03, FR-HRMS-24-05). */
@Service
public class LeaveReportService {

    private static final String SETTING_SMALL_GROUP = "report.small-group-minimum";
    private static final String SETTING_EXPORT_MAX_ROWS = "report.export-max-rows";
    private static final String NO_UNIT_LABEL = "No unit";

    private final ObjectProvider<LeaveFigures> leaveFiguresProvider;
    private final EmployeeLookup employeeLookup;
    private final OrganizationLookup organizationLookup;
    private final AppSettings appSettings;
    private final AuditRecorder auditRecorder;
    private final CurrentUser currentUser;
    private final Clock clock;

    public LeaveReportService(
            ObjectProvider<LeaveFigures> leaveFiguresProvider,
            EmployeeLookup employeeLookup,
            OrganizationLookup organizationLookup,
            AppSettings appSettings,
            AuditRecorder auditRecorder,
            CurrentUser currentUser,
            Clock clock) {
        this.leaveFiguresProvider = leaveFiguresProvider;
        this.employeeLookup = employeeLookup;
        this.organizationLookup = organizationLookup;
        this.appSettings = appSettings;
        this.auditRecorder = auditRecorder;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public LeaveReportResponse leave(int year, UUID departmentId, UUID leaveTypeId) {
        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        UUID effectiveDept = hrView ? departmentId : null;
        UUID effectiveType = hrView ? leaveTypeId : null;
        boolean confidentialAllowed = hrView && currentUser.has(Permissions.LEAVE_CONFIDENTIAL);

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("year", year);
        filters.put("departmentId", effectiveDept);
        filters.put("leaveTypeId", effectiveType);

        LeaveFigures source = leaveFiguresProvider.getIfAvailable();
        List<LeaveFigure> figures = source == null
                ? List.of()
                : source.forYear(new LeaveFigureFilter(year, effectiveDept, effectiveType, confidentialAllowed));

        Map<UUID, String> deptNames = new HashMap<>();
        if (hrView) {
            return buildHrReport(figures, deptNames, filters);
        }
        return buildLeadershipReport(figures, deptNames, filters);
    }

    @Transactional
    public byte[] exportLeaveCsv(int year, UUID departmentId, UUID leaveTypeId) {
        LeaveReportResponse report = leave(year, departmentId, leaveTypeId);
        int maxRows = appSettings.getInt(SETTING_EXPORT_MAX_ROWS);
        if (report.rows().size() > maxRows) {
            throw new AppException(ReportErrorCode.EXPORT_TOO_LARGE,
                    "Export exceeds the maximum of " + maxRows + " rows.");
        }

        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        CsvWriter csv = new CsvWriter();
        if (hrView) {
            csv.row("Staff No", "Employee", "Unit", "Leave Type", "Used Days", "Cancelled Requests");
            for (LeaveRow r : report.rows()) {
                csv.row(r.employee().staffNo(), r.employee().fullName(), r.groupLabel(),
                        r.leaveType(), new BigDecimal(r.used()), r.cancelledRequests());
            }
            csv.row("Total", "", "", "", new BigDecimal(report.totals().used()), report.totals().cancelledRequests());
        } else {
            csv.row("Unit", "Used Days", "Cancelled Requests");
            for (LeaveRow r : report.rows()) {
                csv.row(r.groupLabel(), new BigDecimal(r.used()), r.cancelledRequests());
            }
            LeaveTotals t = report.totals();
            if (t.suppressed()) {
                csv.row("Total", t.suppressedLabel(), "");
            } else {
                csv.row("Total", new BigDecimal(t.used()), t.cancelledRequests());
            }
        }

        auditRecorder.record(AuditEntry.business(
                "report.exported",
                "LEAVE_REPORT",
                UUID.randomUUID(),
                null,
                new FieldChange("view", null, hrView ? "HR" : "AGGREGATE"),
                new FieldChange("rowCount", null, report.rows().size())));

        return csv.toBytes();
    }

    private LeaveReportResponse buildHrReport(List<LeaveFigure> figures, Map<UUID, String> deptNames,
            Map<String, Object> filters) {
        Set<UUID> empIds = figures.stream().map(LeaveFigure::employeeId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, EmployeeRef> employees = employeeLookup.getAll(empIds);

        BigDecimal totalUsed = BigDecimal.ZERO;
        int totalCancelled = 0;
        List<LeaveRow> rows = new ArrayList<>();

        for (LeaveFigure fig : figures) {
            EmployeeRef emp = employees.get(fig.employeeId());
            UUID deptId = fig.departmentId() != null ? fig.departmentId() : (emp == null ? null : emp.departmentId());
            String deptName = departmentName(deptId, deptNames);
            Ref deptRef = deptId == null ? null : new Ref(deptId, deptName);
            EmployeeSummary summary = emp == null
                    ? new EmployeeSummary(fig.employeeId(), "", "", deptName, null)
                    : new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), deptName, emp.positionTitle());

            BigDecimal used = fig.used() == null ? BigDecimal.ZERO : fig.used();
            totalUsed = totalUsed.add(used);
            totalCancelled += fig.cancelledRequests();
            rows.add(new LeaveRow(summary, deptRef, deptName == null ? NO_UNIT_LABEL : deptName,
                    fig.leaveTypeName(), formatDecimal(used), fig.cancelledRequests()));
        }

        rows.sort(Comparator.comparing((LeaveRow r) -> r.employee().staffNo())
                .thenComparing(r -> r.leaveType() == null ? "" : r.leaveType()));

        LeaveTotals totals = new LeaveTotals(formatDecimal(totalUsed), totalCancelled, false, null);
        return new LeaveReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                List.copyOf(rows), totals);
    }

    private LeaveReportResponse buildLeadershipReport(List<LeaveFigure> figures, Map<UUID, String> deptNames,
            Map<String, Object> filters) {
        Map<UUID, UnitLeave> byDept = new HashMap<>();
        Set<UUID> allEmployees = new HashSet<>();
        BigDecimal grandUsed = BigDecimal.ZERO;
        int grandCancelled = 0;

        for (LeaveFigure fig : figures) {
            BigDecimal used = fig.used() == null ? BigDecimal.ZERO : fig.used();
            grandUsed = grandUsed.add(used);
            grandCancelled += fig.cancelledRequests();
            if (fig.employeeId() != null) {
                allEmployees.add(fig.employeeId());
            }
            UnitLeave unit = byDept.computeIfAbsent(fig.departmentId(), k -> new UnitLeave());
            if (fig.employeeId() != null) {
                unit.employees.add(fig.employeeId());
            }
            unit.used = unit.used.add(used);
            unit.cancelled += fig.cancelledRequests();
        }

        int minGroup = Math.max(1, appSettings.getInt(SETTING_SMALL_GROUP));
        if (!allEmployees.isEmpty() && allEmployees.size() < minGroup) {
            return new LeaveReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                    List.of(), new LeaveTotals(null, null, true, "fewer than " + minGroup));
        }

        List<UnitGroup> kept = new ArrayList<>();
        UnitLeave other = new UnitLeave();
        for (Map.Entry<UUID, UnitLeave> entry : byDept.entrySet()) {
            UUID deptId = entry.getKey();
            UnitLeave ul = entry.getValue();
            String deptName = departmentName(deptId, deptNames);
            Ref deptRef = deptId == null ? null : new Ref(deptId, deptName);
            String label = deptName == null ? NO_UNIT_LABEL : deptName;
            if (ul.employees.size() >= minGroup) {
                kept.add(new UnitGroup(deptRef, label, ul));
            } else {
                other.merge(ul);
            }
        }

        kept.sort(Comparator.comparingInt((UnitGroup g) -> g.data().employees.size()).thenComparing(UnitGroup::label));
        while (!other.employees.isEmpty() && other.employees.size() < minGroup && !kept.isEmpty()) {
            other.merge(kept.removeFirst().data());
        }

        List<LeaveRow> candidateRows = new ArrayList<>();
        kept.sort(Comparator.comparing(UnitGroup::label));
        for (UnitGroup g : kept) {
            candidateRows.add(new LeaveRow(null, g.dept(), g.label(), null,
                    formatDecimal(g.data().used), g.data().cancelled));
        }
        if (other.employees.size() >= minGroup) {
            candidateRows.add(new LeaveRow(null, null, SmallGroupSuppressor.OTHER_UNITS_LABEL, null,
                    formatDecimal(other.used), other.cancelled));
        }

        List<LeaveRow> visibleRows = candidateRows.size() <= 1 ? List.of() : List.copyOf(candidateRows);
        LeaveTotals totals = new LeaveTotals(formatDecimal(grandUsed), grandCancelled, false, null);
        return new LeaveReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                visibleRows, totals);
    }

    private String departmentName(UUID departmentId, Map<UUID, String> cache) {
        if (departmentId == null) {
            return null;
        }
        return cache.computeIfAbsent(departmentId, id -> organizationLookup.getDepartment(id).name());
    }

    private static String formatDecimal(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private record UnitGroup(Ref dept, String label, UnitLeave data) {
    }

    private static final class UnitLeave {
        final Set<UUID> employees = new HashSet<>();
        BigDecimal used = BigDecimal.ZERO;
        int cancelled;

        void merge(UnitLeave other) {
            employees.addAll(other.employees);
            used = used.add(other.used);
            cancelled += other.cancelled;
        }
    }
}
