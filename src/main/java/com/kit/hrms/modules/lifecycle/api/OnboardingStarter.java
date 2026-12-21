package com.kit.hrms.modules.lifecycle.api;

import java.time.LocalDate;
import java.util.UUID;

public interface OnboardingStarter {

    /** Null template uses the default. */
    UUID startOnboarding(UUID employeeId, UUID templateId, LocalDate startDate);
}
