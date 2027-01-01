package com.kit.hrms.modules.notification.service;

import com.kit.hrms.modules.notification.api.NotificationCommand;
import com.kit.hrms.modules.notification.api.NotificationSender;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Persists in-app notices AFTER_COMMIT in a REQUIRES_NEW transaction (FR-HRMS-23-01).
 * A failure is logged and never rolls back the business transaction.
 */
@Service
public class JdbcNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(JdbcNotificationSender.class);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;

    public JdbcNotificationSender(JdbcClient jdbc, Clock clock, PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void send(NotificationCommand command) {
        if (command == null || command.recipientUserIds() == null || command.recipientUserIds().isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    persistSafely(command);
                }
            });
        } else {
            persistSafely(command);
        }
    }

    private void persistSafely(NotificationCommand command) {
        try {
            requiresNewTx.executeWithoutResult(status -> {
                Instant now = clock.instant();
                for (UUID userId : command.recipientUserIds()) {
                    if (userId == null) {
                        continue;
                    }
                    jdbc.sql("""
                            insert into notifications (id, event_key, user_id, type, title, body, link_path, created_at)
                            values (:id, :eventKey, :userId, :type, :title, :body, :linkPath, :now)
                            on conflict (event_key, user_id) do nothing
                            """)
                            .param("id", UUID.randomUUID())
                            .param("eventKey", command.eventKey())
                            .param("userId", userId)
                            .param("type", command.type().name())
                            .param("title", truncate(command.title(), 160))
                            .param("body", truncate(command.body(), 500))
                            .param("linkPath", command.linkPath() == null ? null : truncate(command.linkPath(), 200))
                            .param("now", Timestamp.from(now))
                            .update();
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Could not save notification for eventKey={}", command.eventKey(), ex);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
