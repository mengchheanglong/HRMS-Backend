package com.kit.hrms.modules.integration.service;

import com.kit.hrms.modules.integration.entity.ServiceConsumer;
import java.util.Set;

/** Authenticated service caller (AMS or LMS). */
public record ServicePrincipal(
        String principalId,
        ServiceConsumer consumer,
        Set<String> scopes) {

    public ServicePrincipal {
        scopes = Set.copyOf(scopes);
    }
}
