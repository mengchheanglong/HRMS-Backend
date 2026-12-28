package com.kit.hrms.modules.integration;

import com.kit.hrms.modules.employee.api.EmployeeProjectionSource;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.PublishedEmployee;
import com.kit.hrms.modules.leave.api.AvailabilityProjectionSource;
import com.kit.hrms.modules.leave.api.PublishedAvailability;
import com.kit.hrms.modules.organization.api.PublishedUnit;
import com.kit.hrms.modules.organization.api.UnitProjectionSource;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Test-only fallback implementations of projection sources so integration tests can exercise real
 * PostgreSQL snapshots before employee/organization/leave merge their own implementations.
 * Each bean automatically backs off once the owning module provides a real implementation.
 */
@Configuration(proxyBeanMethods = false)
class TestEmployeeProjectionSource {

    @Bean
    @ConditionalOnMissingBean(EmployeeProjectionSource.class)
    EmployeeProjectionSource fallbackEmployeeProjectionSource(JdbcClient jdbc) {
        return () -> jdbc.sql("""
                select e.external_id, e.full_name, e.work_email, d.external_id as unit_id,
                       coalesce(e.position_title, 'Staff') as position_title, e.status,
                       e.status_effective_date, e.revision, e.wire_updated_at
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

    @Bean
    @ConditionalOnMissingBean(UnitProjectionSource.class)
    UnitProjectionSource fallbackUnitProjectionSource(JdbcClient jdbc) {
        return () -> jdbc.sql("""
                select d.external_id, p.external_id as parent_unit_id, d.code, d.name,
                       d.status as unit_status, d.revision, d.wire_updated_at
                from departments d
                left join departments p on p.id = d.parent_id
                order by d.external_id asc
                """)
                .query((rs, rowNum) -> new PublishedUnit(
                        rs.getString("external_id"),
                        rs.getString("parent_unit_id"),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("unit_status"),
                        rs.getLong("revision"),
                        rs.getObject("wire_updated_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    @Bean
    TestAvailabilityStore testAvailabilityStore() {
        return new TestAvailabilityStore();
    }

    @Bean
    @ConditionalOnMissingBean(AvailabilityProjectionSource.class)
    AvailabilityProjectionSource fallbackAvailabilityProjectionSource(TestAvailabilityStore store) {
        return store::snapshot;
    }

    static final class TestAvailabilityStore {
        private final CopyOnWriteArrayList<PublishedAvailability> windows = new CopyOnWriteArrayList<>();

        void setWindows(List<PublishedAvailability> items) {
            windows.clear();
            windows.addAll(items);
        }

        void clear() {
            windows.clear();
        }

        List<PublishedAvailability> snapshot() {
            return List.copyOf(windows);
        }
    }
}
