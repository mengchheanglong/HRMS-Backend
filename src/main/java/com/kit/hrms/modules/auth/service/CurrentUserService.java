package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.modules.auth.dto.CurrentUserResponse;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.organization.api.AssignmentRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CurrentUserService {

    private final CurrentUser currentUser;
    private final UserAccountRepository users;
    private final UserQueries queries;
    private final EmployeeLookup employees;
    private final OrganizationLookup organization;
    private final Clock clock;

    CurrentUserService(CurrentUser currentUser, UserAccountRepository users, UserQueries queries,
            EmployeeLookup employees, OrganizationLookup organization, Clock clock) {
        this.currentUser = currentUser;
        this.users = users;
        this.queries = queries;
        this.employees = employees;
        this.organization = organization;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse get() {
        AuthenticatedUser caller = currentUser.get();
        UserAccount user = users.findById(caller.userId()).orElseThrow(ResourceNotFoundException::new);
        UUID employeeId = caller.employeeId();
        return new CurrentUserResponse(user.getId(), user.getUsername(), user.getEmail(),
                employeeId == null ? null : summary(employeeId), queries.roles(user.getId()),
                caller.permissions().stream().sorted().toList(),
                employeeId == null ? List.of() : List.copyOf(organization.departmentIdsManagedBy(employeeId)),
                caller.mustChangePassword());
    }

    private EmployeeSummary summary(UUID employeeId) {
        EmployeeRef employee = employees.get(employeeId);
        String department = null;
        String position = null;
        try {
            AssignmentRef assignment = organization.assignmentOn(employeeId, LocalDate.now(clock));
            department = organization.getDepartment(assignment.departmentId()).name();
            position = organization.getPosition(assignment.positionId()).title();
        } catch (ResourceNotFoundException ex) {
            // Hired for a future date: there is no assignment yet.
        }
        return new EmployeeSummary(employee.id(), employee.staffNo(), employee.fullName(), department, position);
    }
}
