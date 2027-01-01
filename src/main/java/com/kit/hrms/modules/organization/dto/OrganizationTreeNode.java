package com.kit.hrms.modules.organization.dto;

import java.util.List;
import java.util.UUID;

public record OrganizationTreeNode(
        UUID id,
        String externalId,
        String code,
        String name,
        UUID parentId,
        String status,
        long employeeCount,
        long revision,
        long version,
        List<OrganizationTreeNode> children) {
}
