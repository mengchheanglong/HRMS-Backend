package com.kit.hrms.modules.notification.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.workflow.AttentionKind;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementRequest;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.AnnouncementStatus;
import com.kit.hrms.modules.notification.dto.NotificationDtos.MyAnnouncementResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.NotificationResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.ReminderResponse;
import com.kit.hrms.modules.notification.dto.NotificationDtos.UnreadCountResponse;
import com.kit.hrms.modules.notification.service.AnnouncementService;
import com.kit.hrms.modules.notification.service.NotificationService;
import jakarta.validation.Valid;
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
public class NotificationController {

    private final NotificationService notificationService;
    private final AnnouncementService announcementService;

    public NotificationController(NotificationService notificationService, AnnouncementService announcementService) {
        this.notificationService = notificationService;
        this.announcementService = announcementService;
    }

    @GetMapping("/me/notifications")
    @PreAuthorize("isAuthenticated()")
    public PagedResponse<NotificationResponse> listMine(
            @RequestParam(required = false) Boolean unread,
            @RequestParam(required = false) List<String> type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notificationService.listMine(unread, type, page, size);
    }

    @GetMapping("/me/notifications/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<UnreadCountResponse> unreadCount() {
        return ApiResponse.of(notificationService.unreadCount());
    }

    @PostMapping("/me/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    public void markRead(@PathVariable UUID id) {
        notificationService.markRead(id);
    }

    @PostMapping("/me/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("isAuthenticated()")
    public void markAllRead() {
        notificationService.markAllRead();
    }

    @GetMapping("/reminders")
    @PreAuthorize("hasAuthority('reminder:read')")
    public ApiResponse<List<ReminderResponse>> reminders(@RequestParam(required = false) AttentionKind kind) {
        return ApiResponse.of(notificationService.reminders(kind));
    }

    @GetMapping("/me/announcements")
    @PreAuthorize("isAuthenticated()")
    public PagedResponse<MyAnnouncementResponse> myAnnouncements(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return announcementService.listMine(page, size);
    }

    @GetMapping("/announcements")
    @PreAuthorize("hasAuthority('announcement:manage')")
    public PagedResponse<AnnouncementResponse> listAnnouncements(
            @RequestParam(required = false) AnnouncementStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return announcementService.list(status, q, page, size, sort);
    }

    @PostMapping("/announcements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('announcement:manage')")
    public ApiResponse<AnnouncementResponse> createAnnouncement(@RequestBody @Valid AnnouncementRequest request) {
        return ApiResponse.of(announcementService.create(request));
    }

    @GetMapping("/announcements/{id}")
    @PreAuthorize("hasAuthority('announcement:manage')")
    public ApiResponse<AnnouncementResponse> getAnnouncement(@PathVariable UUID id) {
        return ApiResponse.of(announcementService.get(id));
    }

    @PutMapping("/announcements/{id}")
    @PreAuthorize("hasAuthority('announcement:manage')")
    public ApiResponse<AnnouncementResponse> updateAnnouncement(
            @PathVariable UUID id,
            @RequestBody @Valid AnnouncementRequest request) {
        return ApiResponse.of(announcementService.update(id, request));
    }

    @PostMapping("/announcements/{id}/publish")
    @PreAuthorize("hasAuthority('announcement:manage')")
    public ApiResponse<AnnouncementResponse> publishAnnouncement(@PathVariable UUID id) {
        return ApiResponse.of(announcementService.publish(id));
    }

    @PostMapping("/announcements/{id}/withdraw")
    @PreAuthorize("hasAuthority('announcement:manage')")
    public ApiResponse<AnnouncementResponse> withdrawAnnouncement(@PathVariable UUID id) {
        return ApiResponse.of(announcementService.withdraw(id));
    }
}
