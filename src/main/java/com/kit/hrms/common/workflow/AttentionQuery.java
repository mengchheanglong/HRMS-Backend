package com.kit.hrms.common.workflow;

import java.util.Set;
import java.util.UUID;

/**
 * @param employeeId only this employee, or null for everyone
 * @param permissions of the caller; a source returns nothing for what they may not see
 */
public record AttentionQuery(UUID employeeId, Set<String> permissions) {
}
