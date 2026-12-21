package com.kit.hrms.modules.notification.api;

import java.util.Set;
import java.util.UUID;

public record NotificationCommand(String eventKey, NotificationType type, Set<UUID> recipientUserIds,
        String title, String body, String linkPath) {
}
