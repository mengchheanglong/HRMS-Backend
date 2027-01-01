package com.kit.hrms.modules.organization.dto;

import java.util.UUID;

public record PositionResponse(
        UUID id,
        String code,
        String title,
        String status,
        long version) {
}
