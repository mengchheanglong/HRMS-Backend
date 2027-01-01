package com.kit.hrms.modules.attendance.dto;

import com.kit.hrms.common.response.Decision;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.workflow.RouteTarget;
import com.kit.hrms.modules.attendance.api.DayFlag;
import com.kit.hrms.modules.attendance.api.DayStatus;
import com.kit.hrms.modules.attendance.api.ScheduleKind;
import com.kit.hrms.modules.attendance.api.TimeInterval;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    public enum PatternStatus { ACTIVE, INACTIVE }
    public enum CalendarState { ACTIVE, WITHDRAWN }
    public enum CorrectionKind { REQUEST, DIRECT }
    public enum CorrectionState { PENDING, APPROVED, REJECTED, WITHDRAWN }
    public enum OvertimeStatus { PENDING, APPROVED, REJECTED, CANCELLED }

    public record IntervalDto(@NotNull LocalTime start, @NotNull LocalTime end) {}

    public record PatternDayDto(int dayOfWeek, @NotNull List<@Valid IntervalDto> intervals) {}

    public record WorkPatternRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull List<@Valid PatternDayDto> days,
            Long version) {}

    public record WorkPatternResponse(
            UUID id,
            String name,
            int weeklyMinutes,
            PatternStatus status,
            boolean assigned,
            List<PatternDayDto> days,
            long version) {}

    public record ScheduleAssignmentRequest(
            @NotNull UUID employeeId,
            @NotNull UUID workPatternId,
            @NotNull LocalDate validFrom,
            LocalDate validTo) {}

    public record BulkScheduleRequest(
            @NotEmpty @Size(max = 200) List<@NotNull UUID> employeeIds,
            @NotNull UUID workPatternId,
            @NotNull LocalDate effectiveFrom) {}

    public record ScheduleAssignmentResponse(
            UUID id,
            UUID employeeId,
            Ref workPattern,
            LocalDate validFrom,
            LocalDate validTo) {}

    public record CalendarEntryRequest(@NotNull LocalDate date, @NotBlank @Size(max = 160) String name) {}

    public record CalendarEntryResponse(UUID id, LocalDate date, String name, CalendarState state) {}

    public record ScheduleExceptionRequest(
            @NotNull UUID employeeId,
            @NotNull LocalDate date,
            @NotNull List<@Valid IntervalDto> intervals,
            @NotBlank @Size(max = 500) String reason) {}

    public record ScheduleExceptionResponse(
            UUID id,
            UUID employeeId,
            LocalDate date,
            List<TimeInterval> intervals,
            String reason,
            boolean active) {}

    public record ScheduleDayResponse(
            LocalDate date,
            ScheduleKind kind,
            List<TimeInterval> intervals,
            String source,
            String calendarName,
            String exceptionReason) {}

    public record AttendanceEventDto(UUID id, String type, Instant occurredAt) {}

    public record AttendanceDayResponse(
            EmployeeSummary employee,
            LocalDate workDate,
            ScheduleDayResponse schedule,
            Instant effectiveIn,
            Instant effectiveOut,
            Integer elapsedMinutes,
            Integer deductedMinutes,
            Integer workMinutes,
            DayStatus status,
            Set<DayFlag> flags,
            boolean pendingCorrection,
            List<AttendanceEventDto> events,
            List<CorrectionResponse> corrections) {}

    public record TodayResponse(
            AttendanceDayResponse day,
            boolean canCheckIn,
            boolean canCheckOut,
            Instant serverTime) {}

    public record CorrectionRequest(
            @NotNull LocalDate workDate,
            @NotNull LocalTime checkIn,
            LocalTime checkOut,
            @NotBlank @Size(max = 500) String reason) {}

    public record DirectCorrectionRequest(
            @NotNull UUID employeeId,
            @NotNull LocalDate workDate,
            LocalTime checkIn,
            LocalTime checkOut,
            boolean noAttendance,
            @NotBlank @Size(max = 500) String reason) {}

    public record DecideCorrectionRequest(
            @Size(max = 500) String reason,
            @Size(max = 500) String takeoverReason) {}

    public record CorrectionResponse(
            UUID id,
            EmployeeSummary employee,
            LocalDate workDate,
            CorrectionKind kind,
            Instant oldIn,
            Instant oldOut,
            Instant newIn,
            Instant newOut,
            boolean noAttendance,
            String reason,
            CorrectionState state,
            Decision decision,
            boolean canDecide,
            RouteTarget routedTo,
            Instant submittedAt) {}

    public record CreateOvertimeRequest(
            @NotNull LocalDate workDate,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            @NotBlank @Size(max = 500) String reason) {}

    public record OvertimeResponse(
            UUID id,
            EmployeeSummary employee,
            LocalDate workDate,
            LocalTime startTime,
            LocalTime endTime,
            BigDecimal hours,
            String reason,
            OvertimeStatus status,
            Ref approver,
            Decision decision,
            boolean canDecide) {}
}
