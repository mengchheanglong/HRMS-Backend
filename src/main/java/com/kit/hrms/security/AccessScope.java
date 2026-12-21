package com.kit.hrms.security;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Resource-level checks. See docs/security.md, section 5. Records out of scope look as if they do not exist. */
@Component
public class AccessScope {

    private final CurrentUser currentUser;
    private final DepartmentScopeProvider departments;
    private final Clock clock;

    public AccessScope(CurrentUser currentUser, DepartmentScopeProvider departments, Clock clock) {
        this.currentUser = currentUser;
        this.departments = departments;
        this.clock = clock;
    }

    public void requireSelf(UUID employeeId) {
        if (!currentUser.isSelf(employeeId)) {
            throw new ResourceNotFoundException();
        }
    }

    /** Call this before every approval, correction, role assignment and review. */
    public void requireNotSelf(UUID employeeId) {
        if (currentUser.isSelf(employeeId)) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN);
        }
    }

    /** Passes with {@code allPermission}, or with {@code departmentPermission} for an employee in a managed department. */
    public void requireEmployee(UUID employeeId, String allPermission, String departmentPermission) {
        if (currentUser.has(allPermission)) {
            return;
        }
        boolean inScope = currentUser.has(departmentPermission) && departments.isInDepartments(
                employeeId, managedDepartmentIds(), LocalDate.now(clock));
        if (!inScope) {
            throw new ResourceNotFoundException();
        }
    }

    /**
     * Departments to add to a list query. Empty means no restriction. A present but empty set must return no rows.
     */
    public Optional<Set<UUID>> visibleDepartmentIds(String allPermission) {
        return currentUser.has(allPermission) ? Optional.empty() : Optional.of(managedDepartmentIds());
    }

    private Set<UUID> managedDepartmentIds() {
        UUID employeeId = currentUser.get().employeeId();
        return employeeId == null ? Set.of() : departments.departmentIdsManagedBy(employeeId);
    }
}
