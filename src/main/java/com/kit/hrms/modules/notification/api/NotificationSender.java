package com.kit.hrms.modules.notification.api;

public interface NotificationSender {

    void send(NotificationCommand command);
}
