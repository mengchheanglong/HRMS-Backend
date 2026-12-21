package com.kit.hrms.modules.organization.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.modules.organization.api.AssignmentRef;
import com.kit.hrms.modules.organization.api.DepartmentRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.modules.organization.api.PositionRef;
import com.kit.hrms.security.DepartmentScopeProvider;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcOrganizationLookup implements OrganizationLookup, DepartmentScopeProvider {

    private static final String IN_FORCE = "effective_from <= :date and (effective_to is null or effective_to >= :date)";

    private final JdbcClient jdbc;

    JdbcOrganizationLookup(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public DepartmentRef getDepartment(UUID departmentId) {
        return jdbc.sql("""
                select id, code, name, manager_employee_id, archived_at is not null as archived
                from departments where id = :id
                """).param("id", departmentId).query(DepartmentRef.class).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PositionRef getPosition(UUID positionId) {
        return jdbc.sql("""
                select id, title, department_id, archived_at is not null as archived
                from positions where id = :id
                """).param("id", positionId).query(PositionRef.class).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public AssignmentRef assignmentOn(UUID employeeId, LocalDate date) {
        return jdbc.sql("""
                select id, employee_id, department_id, position_id, approver_employee_id, effective_from, effective_to
                from employee_assignments where employee_id = :employeeId and\s""" + IN_FORCE)
                .param("employeeId", employeeId).param("date", date).query(AssignmentRef.class).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public Set<UUID> departmentIdsManagedBy(UUID employeeId) {
        return jdbc.sql("select id from departments where manager_employee_id = :employeeId and archived_at is null")
                .param("employeeId", employeeId).query(UUID.class).set();
    }

    @Override
    public List<UUID> employeeIdsInDepartment(UUID departmentId, LocalDate date) {
        return jdbc.sql("select employee_id from employee_assignments where department_id = :departmentId and "
                        + IN_FORCE + " order by employee_id")
                .param("departmentId", departmentId).param("date", date).query(UUID.class).list();
    }

    @Override
    public boolean isInDepartments(UUID employeeId, Set<UUID> departmentIds, LocalDate date) {
        if (departmentIds.isEmpty()) {
            return false;
        }
        return jdbc.sql("select exists (select 1 from employee_assignments where employee_id = :employeeId"
                        + " and department_id in (:departmentIds) and " + IN_FORCE + ")")
                .param("employeeId", employeeId).param("departmentIds", departmentIds).param("date", date)
                .query(Boolean.class).single();
    }
}
