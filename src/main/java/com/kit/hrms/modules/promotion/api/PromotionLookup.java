package com.kit.hrms.modules.promotion.api;

import java.util.UUID;

public interface PromotionLookup {

    PromotionRef get(UUID promotionRequestId);
}
