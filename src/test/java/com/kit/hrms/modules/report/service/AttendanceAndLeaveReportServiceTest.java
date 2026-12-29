package com.kit.hrms.modules.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.attendance.api.AttendanceDayRef;
import com.kit.hrms.modules.attendance.api.AttendanceDays;
import com.kit.hrms.modules.attendance.api.DayFlag;
import com.kit.hrms.modules.attendance.api.DayStatus;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.modules.leave.api.LeaveFigure;
import com.kit.hrms.modules.leave.api.LeaveFigureFilter;
import com.kit.hrms.modules.leave.api.LeaveFigures;
import com.kit.hrms.modules.organization.api.DepartmentRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.report.dto.AttendanceReportResponse;
import com.kit.hrms.modules.report.dto.LeaveReportResponse;
import com.kit.hrms.modules.report.entity.ReportErrorCode;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class AttendanceAndLeaveReportServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-12-23T03:00:00Z"), ZoneId.of("Asia/Phnom_Penh"));

    private ObjectProvider<AttendanceDays> attendanceProvider;
    private AttendanceDays attendanceDays;
    private ObjectProvider<LeaveFigures> leaveProvider;
    private LeaveFigures leaveFigures;
    private EmployeeLookup employeeLookup;
    private OrganizationLookup organizationLookup;
    private AppSettings appSettings;
    private AuditRecorder auditRecorder;
    private CurrentUser currentUser;

    private AttendanceReportService attendanceService;
    private LeaveReportService leaveService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        attendanceProvider = mock(ObjectProvider.class);
        attendanceDays = mock(AttendanceDays.class);
        when(attendanceProvider.getIfAvailable()).thenReturn(attendanceDays);

        leaveProvider = mock(ObjectProvider.class);
        leaveFigures = mock(LeaveFigures.class);
        when(leaveProvider.getIfAvailable()).thenReturn(leaveFigures);

        employeeLookup = mock(EmployeeLookup.class);
        organizationLookup = mock(OrganizationLookup.class);
        appSettings = mock(AppSettings.class);
        when(appSettings.getInt("report.small-group-minimum")).thenReturn(3);
        when(appSettings.getInt("report.export-max-rows")).thenReturn(5000);
        auditRecorder = mock(AuditRecorder.class);
        currentUser = mock(CurrentUser.class);

        attendanceService = new AttendanceReportService(attendanceProvider, employeeLookup, organizationLookup,
                appSettings, auditRecorder, currentUser, FIXED_CLOCK);
        leaveService = new LeaveReportService(leaveProvider, employeeLookup, organizationLookup,
                appSettings, auditRecorder, currentUser, FIXED_CLOCK);
    }

    @Test
    @DisplayName("FR-HRMS-24-02 computes exact LF-HRMS-06 attendance totals: 10 scheduled, 7 complete, 1 missing, 1 no record, 1 leave, 1 late, 3340 minutes")
    void attendanceTotalsMatchAcceptanceCriteria() {
        UUID deptId = UUID.randomUUID();
        UUID empId = UUID.randomUUID();
        when(currentUser.has(Permissions.REPORT_HR)).thenReturn(true);
        when(employeeLookup.findRegistered(any())).thenReturn(List.of(
                new EmployeeRef(empId, "DEMO-E-0001", "Demo Lecturer A", "a@test.example",
                        RecordState.REGISTERED, EmployeeStatus.ACTIVE, LocalDate.of(2026, 12, 1),
                        deptId, "Lecturer", false, 1)));
        when(organizationLookup.getDepartment(deptId))
                .thenReturn(new DepartmentRef(deptId, "org_1", "ICT", "Demo Technology Unit", null, true));

        List<AttendanceDayRef> days = new ArrayList<>();
        // 6 normal complete days (6 * 480 = 2880 min) + 1 late complete day (460 min) = 3340 min
        for (int i = 0; i < 6; i++) {
            days.add(new AttendanceDayRef(empId, LocalDate.of(2026, 12, 7 + i), DayStatus.COMPLETE,
                    Set.of(), null, null, 480));
        }
        days.add(new AttendanceDayRef(empId, LocalDate.of(2026, 12, 15), DayStatus.COMPLETE,
                Set.of(DayFlag.LATE), null, null, 460));
        days.add(new AttendanceDayRef(empId, LocalDate.of(2026, 12, 16), DayStatus.MISSING_CHECK_OUT,
                Set.of(), null, null, null));
        days.add(new AttendanceDayRef(empId, LocalDate.of(2026, 12, 17), DayStatus.NO_RECORD,
                Set.of(), null, null, null));
        days.add(new AttendanceDayRef(empId, LocalDate.of(2026, 12, 18), DayStatus.ON_LEAVE,
                Set.of(), null, null, null));

        LocalDate from = LocalDate.of(2026, 12, 7);
        LocalDate to = LocalDate.of(2026, 12, 18);
        when(attendanceDays.days(eq(List.of(empId)), eq(from), eq(to))).thenReturn(days);

        AttendanceReportResponse report = attendanceService.attendance(from, to, null, null);

        assertThat(report.rows()).hasSize(1);
        var row = report.rows().getFirst();
        assertThat(row.scheduledDays()).isEqualTo(10);
        assertThat(row.complete()).isEqualTo(7);
        assertThat(row.missingCheckOut()).isEqualTo(1);
        assertThat(row.noRecord()).isEqualTo(1);
        assertThat(row.onLeave()).isEqualTo(1);
        assertThat(row.lateDays()).isEqualTo(1);
        assertThat(row.workMinutes()).isEqualTo(3340L);
        assertThat(report.totals().workMinutes()).isEqualTo(3340L);
    }

    @Test
    @DisplayName("FR-HRMS-24-02 rejects periods over 92 days or ending today/future")
    void attendancePeriodValidation() {
        // 93 inclusive days -> DATE_RANGE_TOO_LONG
        assertThatThrownBy(() -> attendanceService.attendance(
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 12, 2), null, null))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).code())
                .isEqualTo(ReportErrorCode.DATE_RANGE_TOO_LONG);

        // Ends today (2026-12-23) -> PERIOD_NOT_CLOSED
        assertThatThrownBy(() -> attendanceService.attendance(
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 23), null, null))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).code())
                .isEqualTo(ReportErrorCode.PERIOD_NOT_CLOSED);
    }

    @Test
    @DisplayName("FR-HRMS-24-03 leave report formats exact two-decimal used days and respects confidential permission")
    void leaveReportExactDecimalsAndConfidentialFlag() {
        UUID deptId = UUID.randomUUID();
        UUID empId = UUID.randomUUID();
        when(currentUser.has(Permissions.REPORT_HR)).thenReturn(true);
        when(currentUser.has(Permissions.LEAVE_CONFIDENTIAL)).thenReturn(false);
        when(employeeLookup.getAll(Set.of(empId))).thenReturn(Map.of(empId,
                new EmployeeRef(empId, "DEMO-E-0001", "Demo Lecturer A", null,
                        RecordState.REGISTERED, EmployeeStatus.ACTIVE, LocalDate.of(2026, 12, 1),
                        deptId, "Lecturer", false, 1)));
        when(organizationLookup.getDepartment(deptId))
                .thenReturn(new DepartmentRef(deptId, "org_1", "ICT", "Demo Technology Unit", null, true));
        when(leaveFigures.forYear(new LeaveFigureFilter(2026, null, null, false)))
                .thenReturn(List.of(new LeaveFigure(empId, deptId, "Annual Leave", new BigDecimal("0.50"), 1)));

        LeaveReportResponse report = leaveService.leave(2026, null, null);

        verify(leaveFigures).forYear(new LeaveFigureFilter(2026, null, null, false));
        assertThat(report.rows()).hasSize(1);
        assertThat(report.rows().getFirst().used()).isEqualTo("0.50");
        assertThat(report.rows().getFirst().cancelledRequests()).isEqualTo(1);
        assertThat(report.totals().used()).isEqualTo("0.50");
    }
}
