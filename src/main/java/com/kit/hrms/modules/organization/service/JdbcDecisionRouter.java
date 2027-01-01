package com.kit.hrms.modules.organization.service;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.workflow.RouteReason;
import com.kit.hrms.common.workflow.RouteTarget;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.organization.api.DecisionRoute;
import com.kit.hrms.modules.organization.api.DecisionRouter;
import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.modules.organization.entity.OrganizationErrorCode;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Single implementation of security.md section 6 ("Who decides"). */
@Component
class JdbcDecisionRouter implements DecisionRouter {

    private final ReportingLines reportingLines;
    private final EmployeeLookup employeeLookup;
    private final UserAccounts userAccounts;
    private final CurrentUser currentUser;
    private final AccessScope accessScope;

    JdbcDecisionRouter(
            ReportingLines reportingLines,
            EmployeeLookup employeeLookup,
            UserAccounts userAccounts,
            CurrentUser currentUser,
            AccessScope accessScope) {
        this.reportingLines = reportingLines;
        this.employeeLookup = employeeLookup;
        this.userAccounts = userAccounts;
        this.currentUser = currentUser;
        this.accessScope = accessScope;
    }

    @Override
    public DecisionRoute route(UUID employeeId, boolean confidential) {
        if (confidential) {
            return new DecisionRoute(RouteTarget.HR, null, RouteReason.CONFIDENTIAL);
        }
        Optional<UUID> supOpt = reportingLines.currentSupervisor(employeeId);
        if (supOpt.isPresent()) {
            UUID supId = supOpt.get();
            EmployeeRef sup = employeeLookup.get(supId);
            if (sup.status() == EmployeeStatus.ACTIVE && userAccounts.hasRole(supId, "SUPERVISOR")) {
                return new DecisionRoute(RouteTarget.SUPERVISOR, supId, RouteReason.REPORTING_LINE);
            }
        }
        return new DecisionRoute(RouteTarget.HR, null, RouteReason.NO_ELIGIBLE_SUPERVISOR);
    }

    @Override
    public DecisionRoute requireDecisionMaker(UUID employeeId, boolean confidential, String takeoverReason) {
        accessScope.requireNotSelf(employeeId);
        DecisionRoute route = route(employeeId, confidential);

        if (confidential) {
            if (!currentUser.has(Permissions.LEAVE_CONFIDENTIAL)) {
                throw new AppException(OrganizationErrorCode.NOT_DECISION_MAKER);
            }
            return route;
        }

        if (route.target() == RouteTarget.SUPERVISOR) {
            if (currentUser.isSelf(route.supervisorEmployeeId())
                    && (currentUser.has(Permissions.LEAVE_DECIDE_TEAM)
                            || currentUser.has(Permissions.ATTENDANCE_DECIDE_TEAM))) {
                return route;
            }
            boolean canTakeover = currentUser.has(Permissions.LEAVE_DECIDE_ALL)
                    || currentUser.has(Permissions.ATTENDANCE_CORRECT);
            if (canTakeover) {
                if (takeoverReason == null || takeoverReason.isBlank()) {
                    throw new AppException(CommonErrorCode.VALIDATION_FAILED,
                            "A takeover reason is required when HR decides instead of an eligible supervisor.");
                }
                return new DecisionRoute(RouteTarget.HR, route.supervisorEmployeeId(), RouteReason.TAKEOVER);
            }
            throw new AppException(OrganizationErrorCode.NOT_DECISION_MAKER);
        }

        // Routed to HR (no eligible supervisor)
        if (currentUser.has(Permissions.LEAVE_DECIDE_ALL) || currentUser.has(Permissions.ATTENDANCE_CORRECT)) {
            return route;
        }
        throw new AppException(OrganizationErrorCode.NOT_DECISION_MAKER);
    }
}
