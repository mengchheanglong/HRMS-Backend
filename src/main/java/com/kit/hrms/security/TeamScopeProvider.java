package com.kit.hrms.security;

import java.util.Set;
import java.util.UUID;

/** Implemented by the organization module. */
public interface TeamScopeProvider {

    Set<UUID> currentDirectReports(UUID supervisorEmployeeId);
}
