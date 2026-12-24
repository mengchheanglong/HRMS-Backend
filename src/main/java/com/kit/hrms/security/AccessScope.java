package com.kit.hrms.security;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Record-level checks. See docs/security.md, section 5. Records out of scope look as if they do not exist. */
@Component
public class AccessScope {

    private static final Logger log = LoggerFactory.getLogger(AccessScope.class);

    private final CurrentUser currentUser;
    private final TeamScopeProvider teams;

    public AccessScope(CurrentUser currentUser, TeamScopeProvider teams) {
        this.currentUser = currentUser;
        this.teams = teams;
    }

    public void requireSelf(UUID employeeId) {
        if (!currentUser.isSelf(employeeId)) {
            throw outOfScope();
        }
    }

    /** Call this before every decision and every HR change: status, appointment, line, balance, document, role. */
    public void requireNotSelf(UUID employeeId) {
        if (currentUser.isSelf(employeeId)) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN);
        }
    }

    /** Passes with {@code allPermission}, or with {@code teamPermission} for a current direct report. */
    public void requireEmployee(UUID employeeId, String allPermission, String teamPermission) {
        if (currentUser.has(allPermission)) {
            return;
        }
        if (!currentUser.has(teamPermission) || !team().contains(employeeId)) {
            throw outOfScope();
        }
    }

    /**
     * Employees to add to a list query. Empty means no restriction. A present but empty set must return no rows.
     */
    public Optional<Set<UUID>> visibleEmployeeIds(String allPermission) {
        return currentUser.has(allPermission) ? Optional.empty() : Optional.of(team());
    }

    private Set<UUID> team() {
        UUID employeeId = currentUser.get().employeeId();
        return employeeId == null ? Set.of() : teams.currentDirectReports(employeeId);
    }

    private ResourceNotFoundException outOfScope() {
        log.info("Refused a record outside the scope of user {}", currentUser.userId());
        return new ResourceNotFoundException();
    }
}
