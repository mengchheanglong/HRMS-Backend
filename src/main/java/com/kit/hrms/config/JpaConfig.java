package com.kit.hrms.config;

import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "auditClock")
class JpaConfig {

    @Bean
    DateTimeProvider auditClock(Clock clock) {
        return () -> Optional.of(clock.instant());
    }

    /** Empty for system jobs and public requests. */
    @Bean
    AuditorAware<UUID> auditor(CurrentUser currentUser) {
        return currentUser::findUserId;
    }
}
