package com.kit.hrms.modules.report.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FieldErrorDetail;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.utils.CsvWriter;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.attendance.api.AttendanceDayRef;
import com.kit.hrms.modules.attendance.api.AttendanceDays;
import com.kit.hrms.modules.attendance.api.DayFlag;
import com.kit.hrms.modules.attendance.api.DayStatus;
import com.kit.hrms.modules.employee.api.EmployeeFilter;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.report.dto.AttendanceReportResponse;
import com.kit.hrms.modules.report.dto.AttendanceReportResponse.AttendanceRow;
import com.kit.hrms.modules.report.dto.AttendanceReportResponse.AttendanceTotals;
import com.kit.hrms.modules.report.dto.HeadcountReportResponse;
import com.kit.hrms.modules.report.entity.ReportErrorCode;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Attendance report and audited CSV export (FR-HRMS-24-02, FR-HRMS-24-05). */
@Service
public class AttendanceReportService {

    private static final int MAX_RANGE_DAYS = 92;
    private static final String SETTING_SMALL_GROUP = "report.small-group-minimum";
    private static final String SETTING_EXPORT_MAX_ROWS = "report.export-max-rows";
    private static final String NO_UNIT_LABEL = "No unit";
    private static final Set<DayStatus> SCHEDULED_STATUSES = EnumSet.of(
            DayStatus.COMPLETE, DayStatus.MISSING_CHECK_OUT, DayStatus.NO_RECORD, DayStatus.ON_LEAVE);

    private final ObjectProvider<AttendanceDays> attendanceDaysProvider;
    private final EmployeeLookup employeeLookup;
    private final OrganizationLookup organizationLookup;
    private final AppSettings appSettings;
    private final AuditRecorder auditRecorder;
    private final CurrentUser currentUser;
    private final Clock clock;

    public AttendanceReportService(
            ObjectProvider<AttendanceDays> attendanceDaysProvider,
            EmployeeLookup employeeLookup,
            OrganizationLookup organizationLookup,
            AppSettings appSettings,
            AuditRecorder auditRecorder,
            CurrentUser currentUser,
            Clock clock) {
        this.attendanceDaysProvider = attendanceDaysProvider;
        this.employeeLookup = employeeLookup;
        this.organizationLookup = organizationLookup;
        this.appSettings = appSettings;
        this.auditRecorder = auditRecorder;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AttendanceReportResponse attendance(LocalDate from, LocalDate to, UUID departmentId, UUID employeeId) {
        validatePeriod(from, to);

        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        UUID effectiveDept = hrView ? departmentId : null;
        UUID effectiveEmp = hrView ? employeeId : null;

        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("from", from);
        filters.put("to", to);
        filters.put("departmentId", effectiveDept);
        filters.put("employeeId", effectiveEmp);

        List<EmployeeRef> employees = employeeLookup.findRegistered(new EmployeeFilter(effectiveDept, null));
        if (effectiveEmp != null) {
            employees = employees.stream().filter(e -> effectiveEmp.equals(e.id())).toList();
        }
        List<UUID> employeeIds = employees.stream().map(EmployeeRef::id).toList();
        AttendanceDays source = attendanceDaysProvider.getIfAvailable();
        List<AttendanceDayRef> days = (source == null || employeeIds.isEmpty())
                ? List.of()
                : source.days(employeeIds, from, to);

        Map<UUID, String> deptNames = new HashMap<>();
        if (hrView) {
            return buildHrReport(employees, days, deptNames, filters);
        }
        return buildLeadershipReport(employees, days, deptNames, filters);
    }

    @Transactional
    public byte[] exportAttendanceCsv(LocalDate from, LocalDate to, UUID departmentId, UUID employeeId) {
        AttendanceReportResponse report = attendance(from, to, departmentId, employeeId);
        int maxRows = appSettings.getInt(SETTING_EXPORT_MAX_ROWS);
        if (report.rows().size() > maxRows) {
            throw new AppException(ReportErrorCode.EXPORT_TOO_LARGE,
                    "Export exceeds the maximum of " + maxRows + " rows.");
        }

        boolean hrView = currentUser.has(Permissions.REPORT_HR);
        CsvWriter csv = new CsvWriter();
        if (hrView) {
            csv.row("Staff No", "Employee", "Unit", "Scheduled Days", "Complete", "Missing Check-Out",
                    "No Record", "On Leave", "Unscheduled", "Late Days", "Corrected Days", "Work Minutes");
            for (AttendanceRow r : report.rows()) {
                csv.row(r.employee().staffNo(), r.employee().fullName(), r.groupLabel(),
                        r.scheduledDays(), r.complete(), r.missingCheckOut(), r.noRecord(),
                        r.onLeave(), r.unscheduled(), r.lateDays(), r.correctedDays(), r.workMinutes());
            }
            AttendanceTotals t = report.totals();
            csv.row("Total", "", "", t.scheduledDays(), t.complete(), t.missingCheckOut(), t.noRecord(),
                    t.onLeave(), t.unscheduled(), t.lateDays(), t.correctedDays(), t.workMinutes());
        } else {
            csv.row("Unit", "Scheduled Days", "Complete", "Missing Check-Out", "No Record",
                    "On Leave", "Unscheduled", "Late Days", "Corrected Days", "Work Minutes");
            for (AttendanceRow r : report.rows()) {
                csv.row(r.groupLabel(), r.scheduledDays(), r.complete(), r.missingCheckOut(), r.noRecord(),
                        r.onLeave(), r.unscheduled(), r.lateDays(), r.correctedDays(), r.workMinutes());
            }
            AttendanceTotals t = report.totals();
            if (t.suppressed()) {
                csv.row("Total", t.suppressedLabel(), "", "", "", "", "", "", "", "");
            } else {
                csv.row("Total", t.scheduledDays(), t.complete(), t.missingCheckOut(), t.noRecord(),
                        t.onLeave(), t.unscheduled(), t.lateDays(), t.correctedDays(), t.workMinutes());
            }
        }

        auditRecorder.record(AuditEntry.business(
                "report.exported",
                "ATTENDANCE_REPORT",
                UUID.randomUUID(),
                null,
                new FieldChange("view", null, hrView ? "HR" : "AGGREGATE"),
                new FieldChange("rowCount", null, report.rows().size())));

        return csv.toBytes();
    }

    private void validatePeriod(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Both from and to dates are required.");
        }
        if (to.isBefore(from)) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "End date must be on or after start date.",
                    List.of(new FieldErrorDetail("to", "DATE_RANGE_INVALID",
                            "End date must be on or after the start date.")));
        }
        long inclusiveDays = ChronoUnit.DAYS.between(from, to) + 1;
        if (inclusiveDays > MAX_RANGE_DAYS) {
            throw new AppException(ReportErrorCode.DATE_RANGE_TOO_LONG);
        }
        LocalDate today = LocalDate.now(clock);
        if (!to.isBefore(today)) {
            throw new AppException(ReportErrorCode.PERIOD_NOT_CLOSED);
        }
    }

    private AttendanceReportResponse buildHrReport(List<EmployeeRef> employees, List<AttendanceDayRef> days,
            Map<UUID, String> deptNames, Map<String, Object> filters) {
        Map<UUID, Bucket> byEmployee = new HashMap<>();
        for (AttendanceDayRef day : days) {
            byEmployee.computeIfAbsent(day.employeeId(), id -> new Bucket()).add(day);
        }

        Bucket total = new Bucket();
        List<AttendanceRow> rows = new ArrayList<>();
        for (EmployeeRef emp : employees) {
            Bucket b = byEmployee.getOrDefault(emp.id(), new Bucket());
            total.addAll(b);
            String deptName = departmentName(emp.departmentId(), deptNames);
            Ref deptRef = emp.departmentId() == null ? null : new Ref(emp.departmentId(), deptName);
            EmployeeSummary summary = new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), deptName, emp.positionTitle());
            rows.add(b.toRow(summary, deptRef, deptName == null ? NO_UNIT_LABEL : deptName));
        }

        return new AttendanceReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                List.copyOf(rows), total.toTotals(false, null));
    }

    private AttendanceReportResponse buildLeadershipReport(List<EmployeeRef> employees, List<AttendanceDayRef> days,
            Map<UUID, String> deptNames, Map<String, Object> filters) {
        Map<UUID, UUID> empToDept = new HashMap<>();
        Map<UUID, Set<UUID>> deptEmployees = new HashMap<>();
        for (EmployeeRef emp : employees) {
            empToDept.put(emp.id(), emp.departmentId());
            deptEmployees.computeIfAbsent(emp.departmentId(), k -> new HashSet<>()).add(emp.id());
        }

        Map<UUID, Bucket> byDept = new HashMap<>();
        Bucket grandTotal = new Bucket();
        for (AttendanceDayRef day : days) {
            UUID deptId = empToDept.get(day.employeeId());
            byDept.computeIfAbsent(deptId, k -> new Bucket()).add(day);
            grandTotal.add(day);
        }

        int minGroup = Math.max(1, appSettings.getInt(SETTING_SMALL_GROUP));
        int totalPeople = employees.size();
        if (totalPeople > 0 && totalPeople < minGroup) {
            return new AttendanceReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                    List.of(), grandTotal.toTotals(true, "fewer than " + minGroup));
        }

        List<UnitGroup> kept = new ArrayList<>();
        Bucket otherBucket = new Bucket();
        int otherPeople = 0;

        for (Map.Entry<UUID, Set<UUID>> entry : deptEmployees.entrySet()) {
            UUID deptId = entry.getKey();
            int peopleCount = entry.getValue().size();
            Bucket b = byDept.getOrDefault(deptId, new Bucket());
            String deptName = departmentName(deptId, deptNames);
            Ref deptRef = deptId == null ? null : new Ref(deptId, deptName);
            String label = deptName == null ? NO_UNIT_LABEL : deptName;
            if (peopleCount >= minGroup) {
                kept.add(new UnitGroup(deptRef, label, peopleCount, b));
            } else {
                otherPeople += peopleCount;
                otherBucket.addAll(b);
            }
        }

        kept.sort(Comparator.comparingInt(UnitGroup::people).thenComparing(UnitGroup::label));
        while (otherPeople > 0 && otherPeople < minGroup && !kept.isEmpty()) {
            UnitGroup smallest = kept.removeFirst();
            otherPeople += smallest.people();
            otherBucket.addAll(smallest.bucket());
        }

        List<AttendanceRow> candidateRows = new ArrayList<>();
        kept.sort(Comparator.comparing(UnitGroup::label));
        for (UnitGroup g : kept) {
            candidateRows.add(g.bucket().toRow(null, g.dept(), g.label()));
        }
        if (otherPeople >= minGroup) {
            candidateRows.add(otherBucket.toRow(null, null, SmallGroupSuppressor.OTHER_UNITS_LABEL));
        }

        List<AttendanceRow> visibleRows = candidateRows.size() <= 1 ? List.of() : List.copyOf(candidateRows);
        return new AttendanceReportResponse(filters, clock.instant(), HeadcountReportResponse.DEMO_LABEL,
                visibleRows, grandTotal.toTotals(false, null));
    }

    private String departmentName(UUID departmentId, Map<UUID, String> cache) {
        if (departmentId == null) {
            return null;
        }
        return cache.computeIfAbsent(departmentId, id -> organizationLookup.getDepartment(id).name());
    }

    private record UnitGroup(Ref dept, String label, int people, Bucket bucket) {
    }

    private static final class Bucket {
        int scheduledDays;
        int complete;
        int missingCheckOut;
        int noRecord;
        int onLeave;
        int unscheduled;
        int lateDays;
        int correctedDays;
        long workMinutes;

        void add(AttendanceDayRef day) {
            Set<DayFlag> flags = day.flags() == null ? Set.of() : day.flags();
            boolean isUnscheduled = flags.contains(DayFlag.UNSCHEDULED);
            if (!isUnscheduled && day.status() != null && SCHEDULED_STATUSES.contains(day.status())) {
                scheduledDays++;
            }
            if (day.status() == DayStatus.COMPLETE) {
                complete++;
            } else if (day.status() == DayStatus.MISSING_CHECK_OUT) {
                missingCheckOut++;
            } else if (day.status() == DayStatus.NO_RECORD) {
                noRecord++;
            } else if (day.status() == DayStatus.ON_LEAVE) {
                onLeave++;
            }
            if (isUnscheduled) {
                unscheduled++;
            }
            if (flags.contains(DayFlag.LATE)) {
                lateDays++;
            }
            if (flags.contains(DayFlag.CORRECTED)) {
                correctedDays++;
            }
            if (day.workMinutes() != null) {
                workMinutes += day.workMinutes();
            }
        }

        void addAll(Bucket other) {
            scheduledDays += other.scheduledDays;
            complete += other.complete;
            missingCheckOut += other.missingCheckOut;
            noRecord += other.noRecord;
            onLeave += other.onLeave;
            unscheduled += other.unscheduled;
            lateDays += other.lateDays;
            correctedDays += other.correctedDays;
            workMinutes += other.workMinutes;
        }

        AttendanceRow toRow(EmployeeSummary employee, Ref dept, String label) {
            return new AttendanceRow(employee, dept, label, scheduledDays, complete, missingCheckOut,
                    noRecord, onLeave, unscheduled, lateDays, correctedDays, workMinutes);
        }

        AttendanceTotals toTotals(boolean suppressed, String suppressedLabel) {
            if (suppressed) {
                return new AttendanceTotals(null, null, null, null, null, null, null, null, null, true, suppressedLabel);
            }
            return new AttendanceTotals(scheduledDays, complete, missingCheckOut, noRecord, onLeave,
                    unscheduled, lateDays, correctedDays, workMinutes, false, null);
        }
    }
}
