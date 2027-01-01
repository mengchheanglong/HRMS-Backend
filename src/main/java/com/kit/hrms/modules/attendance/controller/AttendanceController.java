package com.kit.hrms.modules.attendance.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.modules.attendance.api.DayStatus;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.AttendanceDayResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.BulkScheduleRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CalendarEntryRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CalendarEntryResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CorrectionState;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.CreateOvertimeRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.DecideCorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.DirectCorrectionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.OvertimeResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.OvertimeStatus;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.PatternStatus;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleAssignmentRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleAssignmentResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleDayResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleExceptionRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.ScheduleExceptionResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.TodayResponse;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.WorkPatternRequest;
import com.kit.hrms.modules.attendance.dto.AttendanceDtos.WorkPatternResponse;
import com.kit.hrms.modules.attendance.service.AttendanceService;
import com.kit.hrms.modules.attendance.service.OvertimeService;
import com.kit.hrms.modules.attendance.service.WorkScheduleService;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AttendanceController {

    private final WorkScheduleService scheduleService;
    private final AttendanceService attendanceService;
    private final OvertimeService overtimeService;
    private final AccessScope accessScope;
    private final CurrentUser currentUser;

    public AttendanceController(WorkScheduleService scheduleService, AttendanceService attendanceService,
            OvertimeService overtimeService, AccessScope accessScope, CurrentUser currentUser) {
        this.scheduleService = scheduleService;
        this.attendanceService = attendanceService;
        this.overtimeService = overtimeService;
        this.accessScope = accessScope;
        this.currentUser = currentUser;
    }

    // ---- Work patterns & schedules ----

    @GetMapping("/work-patterns")
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<List<WorkPatternResponse>> listPatterns(@RequestParam(required = false) PatternStatus status) {
        return ApiResponse.of(scheduleService.listPatterns(status));
    }

    @PostMapping("/work-patterns")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<WorkPatternResponse> createPattern(@RequestBody @Valid WorkPatternRequest request) {
        return ApiResponse.of(scheduleService.createPattern(request));
    }

    @PutMapping("/work-patterns/{id}")
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<WorkPatternResponse> updatePattern(@PathVariable UUID id,
            @RequestBody @Valid WorkPatternRequest request) {
        return ApiResponse.of(scheduleService.updatePattern(id, request));
    }

    @PostMapping("/work-patterns/{id}/deactivate")
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<WorkPatternResponse> deactivatePattern(@PathVariable UUID id) {
        return ApiResponse.of(scheduleService.deactivatePattern(id));
    }

    @GetMapping("/schedule-assignments")
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<List<ScheduleAssignmentResponse>> listAssignments(@RequestParam UUID employeeId) {
        return ApiResponse.of(scheduleService.listAssignments(employeeId));
    }

    @PostMapping("/schedule-assignments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<ScheduleAssignmentResponse> assignSchedule(
            @RequestBody @Valid ScheduleAssignmentRequest request) {
        return ApiResponse.of(scheduleService.assignSchedule(request));
    }

    @PostMapping("/schedule-assignments/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<List<ScheduleAssignmentResponse>> bulkAssign(@RequestBody @Valid BulkScheduleRequest request) {
        return ApiResponse.of(scheduleService.bulkAssign(request));
    }

    @GetMapping("/calendar-entries")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<CalendarEntryResponse>> listCalendarEntries(@RequestParam int year) {
        return ApiResponse.of(scheduleService.listCalendarEntries(year));
    }

    @PostMapping("/calendar-entries")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('calendar:manage')")
    public ApiResponse<CalendarEntryResponse> createCalendarEntry(@RequestBody @Valid CalendarEntryRequest request) {
        return ApiResponse.of(scheduleService.createCalendarEntry(request));
    }

    @PostMapping("/calendar-entries/{id}/withdraw")
    @PreAuthorize("hasAuthority('calendar:manage')")
    public ApiResponse<CalendarEntryResponse> withdrawCalendarEntry(@PathVariable UUID id) {
        return ApiResponse.of(scheduleService.withdrawCalendarEntry(id));
    }

    @GetMapping("/schedule-exceptions")
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<List<ScheduleExceptionResponse>> listExceptions(@RequestParam UUID employeeId,
            @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.of(scheduleService.listExceptions(employeeId, from, to));
    }

    @PutMapping("/schedule-exceptions")
    @PreAuthorize("hasAuthority('schedule:manage')")
    public ApiResponse<ScheduleExceptionResponse> putException(@RequestBody @Valid ScheduleExceptionRequest request) {
        return ApiResponse.of(scheduleService.putException(request));
    }

    @GetMapping("/schedules")
    @PreAuthorize("hasAnyAuthority('attendance:read:all', 'attendance:read:team', 'schedule:manage')")
    public ApiResponse<List<ScheduleDayResponse>> resolveSchedule(@RequestParam UUID employeeId,
            @RequestParam LocalDate from, @RequestParam LocalDate to) {
        if (!currentUser.has(Permissions.SCHEDULE_MANAGE)) {
            accessScope.requireEmployee(employeeId, Permissions.ATTENDANCE_READ_ALL, Permissions.ATTENDANCE_READ_TEAM);
        }
        boolean includeReason = currentUser.has(Permissions.ATTENDANCE_READ_ALL)
                || currentUser.has(Permissions.SCHEDULE_MANAGE);
        return ApiResponse.of(scheduleService.resolveDetailed(employeeId, from, to, includeReason));
    }

    @GetMapping("/me/work-schedule")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ScheduleDayResponse>> mySchedule(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return ApiResponse.of(scheduleService.resolveDetailed(currentUser.employeeId(), from, to, false));
    }

    // ---- Attendance ----

    @GetMapping("/me/attendance/today")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TodayResponse> today() {
        return ApiResponse.of(attendanceService.today());
    }

    @PostMapping("/me/attendance/check-in")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TodayResponse> checkIn() {
        return ApiResponse.of(attendanceService.checkIn());
    }

    @PostMapping("/me/attendance/check-out")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TodayResponse> checkOut() {
        return ApiResponse.of(attendanceService.checkOut());
    }

    @GetMapping("/me/attendance")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<AttendanceDayResponse>> myAttendance(@RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        return ApiResponse.of(attendanceService.myDays(from, to));
    }

    @GetMapping("/me/attendance/corrections")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<CorrectionResponse>> myCorrections(@RequestParam(required = false) CorrectionState state) {
        return ApiResponse.of(attendanceService.myCorrections(state));
    }

    @PostMapping("/me/attendance/corrections")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CorrectionResponse> requestCorrection(@RequestBody @Valid CorrectionRequest request) {
        return ApiResponse.of(attendanceService.requestCorrection(request));
    }

    @PostMapping("/me/attendance/corrections/{id}/withdraw")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CorrectionResponse> withdrawCorrection(@PathVariable UUID id) {
        return ApiResponse.of(attendanceService.withdrawCorrection(id));
    }

    @GetMapping("/attendance")
    @PreAuthorize("hasAnyAuthority('attendance:read:all', 'attendance:read:team')")
    public PagedResponse<AttendanceDayResponse> listAttendance(
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) DayStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return attendanceService.listDays(from, to, employeeId, departmentId, status, page, size, sort);
    }

    @GetMapping("/attendance/{employeeId}/{date}")
    @PreAuthorize("hasAnyAuthority('attendance:read:all', 'attendance:read:team')")
    public ApiResponse<AttendanceDayResponse> getDayDetail(@PathVariable UUID employeeId,
            @PathVariable LocalDate date) {
        return ApiResponse.of(attendanceService.getDayDetail(employeeId, date));
    }

    @GetMapping("/attendance-corrections")
    @PreAuthorize("hasAnyAuthority('attendance:correct', 'attendance:read:team')")
    public ApiResponse<List<CorrectionResponse>> listCorrections(
            @RequestParam(required = false) CorrectionState state,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) Boolean assignedToMe) {
        return ApiResponse.of(attendanceService.listCorrections(state, employeeId, assignedToMe));
    }

    @GetMapping("/attendance-corrections/{id}")
    @PreAuthorize("hasAnyAuthority('attendance:correct', 'attendance:read:team', 'attendance:decide:team')")
    public ApiResponse<CorrectionResponse> getCorrection(@PathVariable UUID id) {
        return ApiResponse.of(attendanceService.getCorrection(id));
    }

    @PostMapping("/attendance-corrections/{id}/approve")
    @PreAuthorize("hasAnyAuthority('attendance:correct', 'attendance:decide:team')")
    public ApiResponse<CorrectionResponse> approveCorrection(@PathVariable UUID id,
            @RequestBody(required = false) DecideCorrectionRequest request) {
        return ApiResponse.of(attendanceService.approveCorrection(id, request));
    }

    @PostMapping("/attendance-corrections/{id}/reject")
    @PreAuthorize("hasAnyAuthority('attendance:correct', 'attendance:decide:team')")
    public ApiResponse<CorrectionResponse> rejectCorrection(@PathVariable UUID id,
            @RequestBody @Valid DecideCorrectionRequest request) {
        return ApiResponse.of(attendanceService.rejectCorrection(id, request));
    }

    @PostMapping("/attendance/direct-corrections")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('attendance:correct')")
    public ApiResponse<CorrectionResponse> directCorrection(@RequestBody @Valid DirectCorrectionRequest request) {
        return ApiResponse.of(attendanceService.directCorrection(request));
    }

    // ---- Overtime (ATT-06) ----

    @GetMapping("/me/overtime-requests")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<OvertimeResponse>> myOvertime(
            @RequestParam(required = false) OvertimeStatus status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ApiResponse.of(overtimeService.listMine(status, from, to));
    }

    @PostMapping("/me/overtime-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<OvertimeResponse> createOvertime(@RequestBody @Valid CreateOvertimeRequest request) {
        return ApiResponse.of(overtimeService.create(request));
    }

    @PostMapping("/me/overtime-requests/{id}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<OvertimeResponse> cancelOvertime(@PathVariable UUID id) {
        return ApiResponse.of(overtimeService.cancel(id));
    }

    @GetMapping("/overtime-requests")
    @PreAuthorize("hasAnyAuthority('overtime:decide:all', 'overtime:decide:department', 'attendance:read:team')")
    public PagedResponse<OvertimeResponse> listOvertime(
            @RequestParam(required = false) OvertimeStatus status,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Boolean assignedToMe,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return overtimeService.list(status, departmentId, employeeId, from, to, assignedToMe, page, size, sort);
    }

    @PostMapping("/overtime-requests/{id}/approve")
    @PreAuthorize("hasAnyAuthority('overtime:decide:all', 'overtime:decide:department', 'attendance:decide:team')")
    public ApiResponse<OvertimeResponse> approveOvertime(@PathVariable UUID id,
            @RequestBody(required = false) DecideCorrectionRequest request) {
        return ApiResponse.of(overtimeService.approve(id, request));
    }

    @PostMapping("/overtime-requests/{id}/reject")
    @PreAuthorize("hasAnyAuthority('overtime:decide:all', 'overtime:decide:department', 'attendance:decide:team')")
    public ApiResponse<OvertimeResponse> rejectOvertime(@PathVariable UUID id,
            @RequestBody @Valid DecideCorrectionRequest request) {
        return ApiResponse.of(overtimeService.reject(id, request));
    }
}
