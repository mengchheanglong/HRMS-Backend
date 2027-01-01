package com.kit.hrms.modules.organization.dto;

import java.util.UUID;

public record DepartmentResponse(
        UUID id,
        String externalId,
        String code,
        String name,
        UUID parentId,
        String status,
        long revision,
        long version) {
}
