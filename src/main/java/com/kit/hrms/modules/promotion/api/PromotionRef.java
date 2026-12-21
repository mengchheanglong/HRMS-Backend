package com.kit.hrms.modules.promotion.api;

import java.time.LocalDate;
import java.util.UUID;

public record PromotionRef(UUID id, UUID employeeId, PromotionType type, PromotionStatus status,
        LocalDate effectiveDate) {
}
