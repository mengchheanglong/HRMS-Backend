package com.kit.hrms.modules.benefit.api;

import java.util.UUID;

public interface BenefitEnrollmentLookup {

    BenefitEnrollmentRef get(UUID enrollmentId);
}
