package com.kit.hrms.modules.notification.dto;

import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.workflow.AttentionKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public enum AnnouncementAudience {
        ALL,
        DEPARTMENTS,
        EMPLOYEES
    }

    public enum AnnouncementStatus {
        DRAFT,
        PUBLISHED,
        WITHDRAWN
    }

    public record NotificationResponse(
            UUID id,
            String type,
            String title,
            String body,
            String linkPath,
            boolean read,
            Instant createdAt) {
    }

    public record UnreadCountResponse(long count) {
    }

    public record ReminderResponse(
            AttentionKind kind,
            EmployeeSummary employee,
            LocalDate date,
            long daysLeft,
            String linkPath) {
    }

    public record AnnouncementRequest(
            @NotBlank @Size(max = 160) String title,
            @NotBlank @Size(max = 5000) String body,
            @NotNull AnnouncementAudience audience,
            List<UUID> departmentIds,
            List<UUID> employeeIds,
            LocalDate expiresOn,
            Long version) {
    }

    public record AnnouncementResponse(
            UUID id,
            String title,
            String body,
            AnnouncementAudience audience,
            List<UUID> departmentIds,
            List<UUID> employeeIds,
            LocalDate expiresOn,
            AnnouncementStatus status,
            Instant publishedAt,
            int recipientCount,
            int readCount,
            long version) {
    }

    public record MyAnnouncementResponse(
            UUID id,
            String title,
            String body,
            Instant publishedAt) {
    }
}
