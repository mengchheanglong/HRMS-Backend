package com.kit.hrms.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turned off in tests, which call the job methods directly. */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty(name = "hrms.scheduling-enabled", matchIfMissing = true)
class SchedulingConfig {
}
