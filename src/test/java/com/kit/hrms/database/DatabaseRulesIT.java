package com.kit.hrms.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kit.hrms.security.Permissions;
import com.kit.hrms.support.IntegrationTest;
import java.lang.reflect.Field;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

class DatabaseRulesIT extends IntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"update audit_events set action = 'x'", "delete from audit_events",
        "truncate audit_events", "drop table audit_events"})
    @DisplayName("ADM-03 the application cannot change the audit log")
    void auditIsAppendOnly(String sql) {
        // JdbcClient hides the driver's text in the cause.
        assertThatThrownBy(() -> jdbc.sql(sql).update()).rootCause()
                .hasMessageMatching("(?s).*(permission denied|must be owner).*");
    }

    @Test
    @DisplayName("ORG-02 assignments of one employee cannot overlap, but may be adjacent")
    void assignmentsDoNotOverlap() {
        UUID employee = accounts.createEmployee();
        UUID department = accounts.createDepartment(null);
        accounts.assign(employee, department, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 6, 30));
        accounts.assign(employee, department, LocalDate.of(2026, 7, 1), null);
        assertThatThrownBy(() -> accounts.assign(employee, department, LocalDate.of(2026, 6, 30), LocalDate.of(2026, 6, 30)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("AUTH-03 the permission constants match the seeded permissions")
    void permissionsMatchCode() throws IllegalAccessException {
        Set<String> constants = new TreeSet<>();
        for (Field field : Permissions.class.getFields()) {
            constants.add((String) field.get(null));
        }
        assertThat(new TreeSet<>(jdbc.sql("select code from permissions").query(String.class).set()))
                .isEqualTo(constants);
    }

    @Test
    @DisplayName("AUTH-03 only payroll roles hold pay permissions")
    void payPermissions() {
        assertThat(jdbc.sql("""
                select r.code from roles r join role_permissions rp on rp.role_id = r.id
                join permissions p on p.id = rp.permission_id
                where p.code in ('compensation:manage', 'payroll:manage')
                """).query(String.class).set()).containsExactly("PAYROLL_OFFICER");
        assertThat(jdbc.sql("""
                select r.code from roles r join role_permissions rp on rp.role_id = r.id
                join permissions p on p.id = rp.permission_id where p.code = 'report:payroll'
                """).query(String.class).set()).containsExactlyInAnyOrder("PAYROLL_OFFICER", "PAYROLL_REPORT_VIEWER");
    }

    @Test
    @DisplayName("NFR-10 the demo data loads on an empty database and can be loaded again")
    void demoSeed() throws Exception {
        try (var owner = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()); var statement = owner.createStatement()) {
            statement.execute("create database demo");
        }
        String url = POSTGRES.getJdbcUrl().replace("/hrms", "/demo");
        Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword())
                .placeholders(Map.of("app_user", "hrms_app"))
                .locations("classpath:db/migration", "classpath:db/demo").load().migrate();
        try (var demo = DriverManager.getConnection(url, POSTGRES.getUsername(), POSTGRES.getPassword());
                var statement = demo.createStatement()) {
            // Flyway runs a repeatable migration again only when its checksum changes.
            statement.execute("update flyway_schema_history set checksum = 1 where version is null");
            Flyway.configure().dataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .placeholders(Map.of("app_user", "hrms_app"))
                    .locations("classpath:db/migration", "classpath:db/demo").load().migrate();
            try (var rows = statement.executeQuery("""
                    select (select count(*) from employees), (select count(*) from users),
                           (select count(distinct role_id) from user_roles), nextval('employee_staff_no_seq')
                    """)) {
                rows.next();
                assertThat(new long[] {rows.getLong(1), rows.getLong(2), rows.getLong(3), rows.getLong(4)})
                        .containsExactly(10, 7, 7, 11);
            }
        }
    }
}
