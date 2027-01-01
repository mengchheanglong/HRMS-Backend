package com.kit.hrms.modules.lifecycle.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.Ref;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LifecycleDtos {

    private LifecycleDtos() {
    }

    public enum ChecklistType { ONBOARDING, OFFBOARDING }
    public enum TaskCategory { DOCUMENT, ORIENTATION, EQUIPMENT, ACCESS, CLEARANCE, OTHER }
    public enum DefaultAssignee { EMPLOYEE, MANAGER, HR, SYSTEM_ADMIN }
    public enum ChecklistStatus { IN_PROGRESS, COMPLETED, CANCELLED }
    public enum TaskStatus { PENDING, COMPLETED, WAIVED }
    public enum DepartureType { RESIGNATION, TERMINATION, CONTRACT_END }
    public enum DepartureStatus { PLANNED, COMPLETED, CANCELLED }
    public enum ClearanceStatus { PENDING, CLEARED }

    public record TemplateItemRequest(
            @NotBlank @Size(max = 160) String title,
            @NotNull TaskCategory category,
            @NotNull DefaultAssignee defaultAssignee,
            int dueOffsetDays) {}

    public record TemplateItemResponse(
            UUID id,
            int position,
            String title,
            TaskCategory category,
            DefaultAssignee defaultAssignee,
            int dueOffsetDays) {}

    public record ChecklistTemplateRequest(
            @NotBlank @Size(max = 160) String name,
            @NotNull ChecklistType type,
            boolean isDefault,
            boolean active,
            @NotEmpty @Size(max = 50) List<@Valid TemplateItemRequest> items,
            Long version) {}

    public record ChecklistTemplateResponse(
            UUID id,
            String name,
            ChecklistType type,
            boolean isDefault,
            boolean active,
            List<TemplateItemResponse> items,
            long version) {}

    public record StartChecklistRequest(
            @NotNull UUID employeeId,
            UUID templateId,
            @NotNull LocalDate startDate) {}

    public record TaskRequest(
            @NotBlank @Size(max = 160) String title,
            @NotNull TaskCategory category,
            UUID assigneeUserId,
            @NotNull LocalDate dueDate,
            Long version) {}

    public record CompleteTaskRequest(@Size(max = 500) String note) {}

    public record ReasonRequest(@NotBlank @Size(max = 500) String reason) {}

    public record ChecklistProgress(int total, int completed, int waived, int overdue) {}

    public record TaskResponse(
            UUID id,
            UUID checklistId,
            EmployeeSummary employee,
            String title,
            TaskCategory category,
            Ref assignee,
            LocalDate dueDate,
            TaskStatus status,
            boolean overdue,
            Ref completedBy,
            Instant completedAt,
            String waiveReason,
            String note,
            long version) {}

    public record ChecklistResponse(
            UUID id,
            EmployeeSummary employee,
            ChecklistType type,
            LocalDate startDate,
            ChecklistStatus status,
            ChecklistProgress progress,
            List<TaskResponse> tasks) {}

    public record DepartureRequest(
            UUID employeeId,
            @NotNull LocalDate departureDate,
            @NotNull DepartureType type,
            @NotBlank @Size(max = 500) String reason,
            UUID templateId,
            Long version) {}

    public record DepartureResponse(
            UUID id,
            EmployeeSummary employee,
            LocalDate departureDate,
            DepartureType type,
            String reason,
            DepartureStatus status,
            ClearanceStatus clearanceStatus,
            Ref clearedBy,
            Instant clearedAt,
            Instant accessEndedAt,
            ChecklistResponse checklist,
            int equipmentOutstanding,
            long version) {}

    public record EquipmentRequest(
            @NotNull UUID employeeId,
            @NotBlank @Size(max = 160) String itemName,
            @Size(max = 80) String serialNo,
            @NotNull LocalDate issuedOn,
            @Size(max = 500) String note) {}

    public record ReturnEquipmentRequest(
            @NotNull LocalDate returnedOn,
            @NotBlank @Size(max = 160) String returnCondition) {}

    public record EquipmentResponse(
            UUID id,
            EmployeeSummary employee,
            String itemName,
            String serialNo,
            LocalDate issuedOn,
            LocalDate returnedOn,
            String returnCondition,
            String note) {}
}
