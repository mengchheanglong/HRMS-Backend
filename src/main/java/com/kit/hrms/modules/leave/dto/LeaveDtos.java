package com.kit.hrms.modules.leave.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.kit.hrms.common.response.Decision;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.workflow.RouteReason;
import com.kit.hrms.common.workflow.RouteTarget;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LeaveDtos {

    private LeaveDtos() {
    }

    public enum LeaveTypeStatus { ACTIVE, INACTIVE }
    public enum DayPart { FULL, FIRST_HALF, SECOND_HALF }
    public enum LeaveState { PENDING, APPROVED, REJECTED, WITHDRAWN, CANCELLED }
    public enum LedgerKind { OPENING, ADJUSTMENT, DEBIT, REVERSAL }
    public enum CancellationState { PENDING, ACCEPTED, DECLINED }

    public record LeaveTypeRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            boolean balanceTracked,
            boolean confidential,
            Long version) {}

    public record LeaveTypeResponse(
            UUID id,
            String code,
            String name,
            boolean balanceTracked,
            boolean confidential,
            LeaveTypeStatus status,
            boolean inUse,
            long version) {}

    public record LedgerEntryRequest(
            @NotNull UUID employeeId,
            @NotNull UUID leaveTypeId,
            int year,
            @NotNull BigDecimal quantity,
            @NotBlank @Size(max = 500) String reason) {}

    public record BulkOpeningRequest(
            @NotNull UUID leaveTypeId,
            int year,
            @NotNull BigDecimal quantity,
            @NotBlank @Size(max = 500) String reason) {}

    public record BulkOpeningResponse(int created, int skipped) {}

    public record LeaveBalanceResponse(
            String id,
            EmployeeSummary employee,
            Ref leaveType,
            int year,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal availableDays,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal requested,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal used,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal opening,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal adjusted) {}

    public record LedgerEntryResponse(
            UUID id,
            LedgerKind kind,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
            UUID leaveRequestId,
            Ref actor,
            String reason,
            Instant createdAt) {}

    public record LeavePreviewRequest(
            @NotNull UUID leaveTypeId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull DayPart dayPart) {}

    public record LeavePreviewDay(
            LocalDate date,
            String kind,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity) {}

    public record LeavePreviewResponse(
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
            List<LeavePreviewDay> days,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balanceAfter,
            List<String> problems) {}

    public record CreateLeaveRequest(
            @NotNull UUID requestKey,
            @NotNull UUID leaveTypeId,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            @NotNull DayPart dayPart,
            @Size(max = 500) String approverNote,
            @Size(max = 500) String privateReason) {}

    public record ApproveLeaveRequest(
            @NotNull Long version,
            @NotNull BigDecimal expectedQuantity,
            @Size(max = 500) String takeoverReason) {}

    public record RejectLeaveRequest(
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 500) String takeoverReason) {}

    public record CancellationRequestBody(
            @NotBlank @Size(max = 500) String reason) {}

    public record DecideCancellationRequest(
            @Size(max = 500) String reason,
            @Size(max = 500) String takeoverReason) {}

    public record CancellationResponse(
            UUID id,
            UUID leaveRequestId,
            EmployeeSummary employee,
            LocalDate startDate,
            LocalDate endDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
            boolean direct,
            String reason,
            CancellationState state,
            Decision decision,
            boolean canDecide,
            RouteTarget routedTo,
            Instant createdAt) {}

    public record TeamLeaveOverlap(String employeeName, LocalDate startDate, LocalDate endDate) {}

    public record LeaveRequestResponse(
            UUID id,
            EmployeeSummary employee,
            Ref leaveType,
            boolean confidential,
            LocalDate startDate,
            LocalDate endDate,
            DayPart dayPart,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
            String approverNote,
            String privateReason,
            LeaveState state,
            Decision decision,
            CancellationResponse cancellation,
            Instant submittedAt,
            RouteTarget routedTo,
            RouteReason routeReason,
            boolean canDecide,
            boolean canWithdraw,
            boolean canRequestCancellation,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal currentQuantity,
            Boolean balanceSufficient,
            List<TeamLeaveOverlap> teamLeave,
            long version) {}

    public record LeaveCalendarItem(
            UUID requestId,
            EmployeeSummary employee,
            LocalDate startDate,
            LocalDate endDate,
            DayPart dayPart,
            LeaveState status) {}
}
