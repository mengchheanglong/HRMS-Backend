package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.modules.auth.dto.CurrentUserResponse;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.CurrentUser;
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

    CurrentUserService(CurrentUser currentUser, UserAccountRepository users, UserQueries queries,
            EmployeeLookup employees, OrganizationLookup organization) {
        this.currentUser = currentUser;
        this.users = users;
        this.queries = queries;
        this.employees = employees;
        this.organization = organization;
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse get() {
        AuthenticatedUser caller = currentUser.get();
        UserAccount user = users.findById(caller.userId()).orElseThrow(ResourceNotFoundException::new);
        // Nobody learns anything about an employee through an account whose employment has ended.
        EmployeeSummary employee = caller.employeeId() == null || !caller.employmentActive()
                ? null : summary(caller.employeeId());
        return new CurrentUserResponse(user.getId(), user.getUsername(),
                employee == null ? user.getUsername() : employee.fullName(), employee, queries.roles(user.getId()),
                caller.permissions().stream().sorted().toList(), caller.employmentActive(),
                caller.mustChangePassword());
    }

    private EmployeeSummary summary(UUID employeeId) {
        EmployeeRef employee = employees.get(employeeId);
        String department = employee.departmentId() == null
                ? null : organization.getDepartment(employee.departmentId()).name();
        return new EmployeeSummary(employee.id(), employee.staffNo(), employee.fullName(), department,
                employee.positionTitle());
    }
}
