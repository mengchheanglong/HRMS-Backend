package com.kit.hrms.modules.employee.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.modules.employee.api.EmployeeFilter;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcEmployeeLookup implements EmployeeLookup {

    private static final String SELECT = """
            select id, staff_no, full_name, work_email, record_state, status, status_effective_date, department_id,
                position_title, academic_scheduling, revision
            from employees
            """;

    private final JdbcClient jdbc;

    JdbcEmployeeLookup(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public EmployeeRef get(UUID employeeId) {
        return jdbc.sql(SELECT + "where id = :id").param("id", employeeId).query(EmployeeRef.class).optional()
                .orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public Map<UUID, EmployeeRef> getAll(Collection<UUID> employeeIds) {
        if (employeeIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql(SELECT + "where id in (:ids)").param("ids", employeeIds).query(EmployeeRef.class).stream()
                .collect(Collectors.toMap(EmployeeRef::id, Function.identity()));
    }

    @Override
    public List<EmployeeRef> findRegistered(EmployeeFilter filter) {
        return jdbc.sql(SELECT + """
                where record_state = 'REGISTERED'
                  and (cast(:departmentId as uuid) is null or department_id = :departmentId)
                  and (cast(:status as varchar) is null or status = :status)
                order by staff_no
                """).param("departmentId", filter.departmentId())
                .param("status", filter.status() == null ? null : filter.status().name())
                .query(EmployeeRef.class).list();
    }

    @Override
    public List<EmployeeRef> findEmployedBetween(LocalDate from, LocalDate to) {
        return jdbc.sql(SELECT + """
                where record_state = 'REGISTERED' and hire_date <= :to and (departure_date is null or departure_date >= :from)
                order by staff_no
                """).param("from", from).param("to", to).query(EmployeeRef.class).list();
    }
}
