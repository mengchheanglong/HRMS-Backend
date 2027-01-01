package com.kit.hrms.modules.selfservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FileInfo;
import com.kit.hrms.common.response.Ref;
import com.kit.hrms.common.workflow.DecisionType;
import com.kit.hrms.common.workflow.RouteReason;
import com.kit.hrms.common.workflow.RouteTarget;
import com.kit.hrms.modules.attendance.api.DayFlag;
import com.kit.hrms.modules.attendance.api.DayStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class SelfServiceDtos {

    private SelfServiceDtos() {
    }

    public enum HrRequestCategory { CONFIRMATION_LETTER, PROFILE_CORRECTION, OTHER_HR }
    public enum HrRequestState { SUBMITTED, IN_REVIEW, COMPLETED, REJECTED, WITHDRAWN }

    public record MyProfileResponse(
            UUID id,
            String staffNo,
            String fullName,
            String workEmail,
            String status,
            LocalDate statusEffectiveFrom,
            Ref department,
            Ref position,
            Ref supervisor,
            String privateContact) {}

    public record CreateHrRequest(
            @NotNull UUID requestKey,
            @NotNull HrRequestCategory category,
            @NotBlank @Size(max = 160) String subject,
            @NotBlank @Size(max = 4000) String details) {}

    public record TakeHrRequest(@Size(max = 500) String reason) {}

    public record CompleteHrRequest(@Size(max = 4000) String responseText) {}

    public record RejectHrRequest(@NotBlank @Size(max = 500) String reason) {}

    public record HrRequestResponse(
            UUID id,
            EmployeeSummary employee,
            HrRequestCategory category,
            String subject,
            String details,
            HrRequestState state,
            Ref assignedTo,
            String responseText,
            FileInfo file,
            String decisionReason,
            Instant createdAt,
            Instant reviewStartedAt,
            Instant closedAt) {}

    public record TeamTodayStatus(DayStatus status, Set<DayFlag> flags) {}

    public record TeamMemberResponse(
            EmployeeSummary employee,
            String status,
            TeamTodayStatus today) {}

    public record TeamLeaveEntry(
            LocalDate startDate,
            LocalDate endDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
            String leaveType) {}

    public record TeamSummaryResponse(
            EmployeeSummary employee,
            int scheduledDays,
            Map<DayStatus, Integer> daysByStatus,
            int lateDays,
            int workMinutes,
            List<TeamLeaveEntry> leave) {}

    public record PendingDecisionResponse(
            DecisionType type,
            UUID id,
            EmployeeSummary employee,
            LocalDate from,
            LocalDate to,
            Instant submittedAt,
            RouteTarget routedTo,
            RouteReason routeReason) {}
}
