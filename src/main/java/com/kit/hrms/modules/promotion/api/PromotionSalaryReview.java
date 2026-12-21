package com.kit.hrms.modules.promotion.api;

import java.util.UUID;

public interface PromotionSalaryReview {

    /** Called when payroll saves a linked compensation. */
    void markAdjusted(UUID promotionRequestId);
}
