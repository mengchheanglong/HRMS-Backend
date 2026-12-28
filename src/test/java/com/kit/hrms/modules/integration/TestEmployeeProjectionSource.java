package com.kit.hrms.modules.integration;

import com.kit.hrms.modules.employee.api.EmployeeProjectionSource;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.PublishedEmployee;
import java.time.OffsetDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Test-only JDBC implementation of EmployeeProjectionSource so integration tests can exercise real
 * PostgreSQL snapshots before the employee module merges its own implementation.
 * Automatically backs off once a real EmployeeProjectionSource bean exists.
 */
@Configuration(proxyBeanMethods = false)
class TestEmployeeProjectionSource {

    @Bean
    @ConditionalOnMissingBean(EmployeeProjectionSource.class)
    EmployeeProjectionSource fallbackEmployeeProjectionSource(JdbcClient jdbc) {
        return () -> jdbc.sql("""
                select e.external_id, e.full_name, e.work_email, d.external_id as unit_id,
                       e.position_title, e.status, e.status_effective_date, e.revision, e.wire_updated_at
                from employees e
                left join departments d on d.id = e.department_id
                where e.record_state = 'REGISTERED'
                order by e.external_id asc
                """)
                .query((rs, rowNum) -> new PublishedEmployee(
                        rs.getString("external_id"),
                        rs.getString("full_name"),
                        rs.getString("work_email"),
                        rs.getString("unit_id"),
                        rs.getString("position_title"),
                        rs.getString("status") == null ? null : EmployeeStatus.valueOf(rs.getString("status")),
                        rs.getDate("status_effective_date") == null ? null
                                : rs.getDate("status_effective_date").toLocalDate(),
                        rs.getLong("revision"),
                        rs.getObject("wire_updated_at", OffsetDateTime.class) == null ? null
                                : rs.getObject("wire_updated_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
