package com.kit.hrms.modules.administration.dto;

import java.time.Instant;

public record SettingResponse(
        String key,
        String category,
        String valueType,
        String value,
        String description,
        String policyId,
        Instant updatedAt,
        long version) {
}
