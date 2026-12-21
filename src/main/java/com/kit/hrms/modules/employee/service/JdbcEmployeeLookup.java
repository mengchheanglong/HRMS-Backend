package com.kit.hrms.modules.employee.service;

import com.kit.hrms.common.exception.ResourceNotFoundException;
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
            select id, staff_no, full_name, work_email, status, employment_type, hire_date, departure_date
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

    /** Unknown IDs are left out of the result. */
    @Override
    public Map<UUID, EmployeeRef> getAll(Collection<UUID> employeeIds) {
        if (employeeIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql(SELECT + "where id in (:ids)").param("ids", employeeIds).query(EmployeeRef.class).stream()
                .collect(Collectors.toMap(EmployeeRef::id, Function.identity()));
    }

    @Override
    public List<EmployeeRef> findEmployedBetween(LocalDate from, LocalDate to) {
        return jdbc.sql(SELECT + """
                where hire_date <= :to and (departure_date is null or departure_date >= :from)
                order by staff_no
                """).param("from", from).param("to", to).query(EmployeeRef.class).list();
    }
}
