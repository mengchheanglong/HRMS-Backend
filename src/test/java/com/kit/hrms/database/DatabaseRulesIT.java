package com.kit.hrms.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kit.hrms.modules.organization.api.ReportingLines;
import com.kit.hrms.security.Permissions;
import com.kit.hrms.support.IntegrationTest;
import java.lang.reflect.Field;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class DatabaseRulesIT extends IntegrationTest {

    @Autowired
    private ReportingLines reportingLines;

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
    @DisplayName("FR-HRMS-02-04 one open reporting line per employee, and nobody supervises themselves")
    void reportingLines() {
        UUID employee = accounts.createEmployee();
        UUID first = accounts.createEmployee();
        UUID second = accounts.createEmployee();
        accounts.reportsTo(employee, first);
        accounts.reportsTo(employee, second);
        assertThat(reportingLines.currentSupervisor(employee)).contains(second);
        assertThat(reportingLines.currentDirectReports(first)).isEmpty();
        assertThat(reportingLines.currentDirectReports(second)).containsExactly(employee);
        assertThatThrownBy(() -> jdbc.sql("""
                insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on,
                    created_at, updated_at, version)
                values (gen_random_uuid(), :employee, :first, date '2026-12-01', now(), now(), 0)
                """).param("employee", employee).param("first", first).update())
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> accounts.reportsTo(first, first)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("FR-HRMS-03-03 one current appointment per employee")
    void currentAppointment() {
        UUID employee = accounts.createEmployee();
        UUID position = accounts.createPosition();
        String insert = """
                insert into appointments (id, employee_id, appointment_type, position_id, start_date, state,
                    created_at, updated_at, version)
                values (gen_random_uuid(), :employee, 'FULL_TIME', :position, date '2026-12-01', :state, now(), now(), 0)
                """;
        for (String state : new String[] {"ENDED", "CURRENT", "PLANNED"}) {
            jdbc.sql(insert).param("employee", employee).param("position", position).param("state", state).update();
        }
        assertThatThrownBy(() -> jdbc.sql(insert).param("employee", employee).param("position", position)
                .param("state", "CURRENT").update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("FR-HRMS-01-02 a staff number is unique without regard to case")
    void staffNumber() {
        UUID employee = accounts.createEmployee();
        UUID other = accounts.createEmployee();
        assertThatThrownBy(() -> jdbc.sql("""
                update employees set staff_no = (select lower(staff_no) from employees where id = :employee)
                where id = :other
                """).param("employee", employee).param("other", other).update())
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
    @DisplayName("XR-HRMS-02 the restricted permissions come only with their add-on role")
    void addOnPermissions() {
        assertThat(jdbc.sql("""
                select r.code || ' ' || p.code from roles r join role_permissions rp on rp.role_id = r.id
                join permissions p on p.id = rp.permission_id
                where p.code in ('contract:manage', 'employee:restricted', 'document:restricted', 'leave:confidential',
                    'setting:hr', 'leave-balance:adjust')
                """).query(String.class).set()).containsExactlyInAnyOrder("HR_CONTRACT contract:manage",
                "HR_RESTRICTED employee:restricted", "HR_RESTRICTED document:restricted",
                "HR_RESTRICTED leave:confidential", "HR_SETUP setting:hr", "HR_SETUP leave-balance:adjust");
        assertThat(jdbc.sql("select count(*) from permissions where id not in (select permission_id from role_permissions)")
                .query(Integer.class).single()).isZero();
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
        try (var demo = createDatabase("demo"); var statement = demo.createStatement()) {
            migrate("demo", null, "classpath:db/migration", "classpath:db/demo");
            // Flyway runs a repeatable migration again only when its checksum changes.
            statement.execute("update flyway_schema_history set checksum = 1 where version is null");
            migrate("demo", null, "classpath:db/migration", "classpath:db/demo");
            assertThat(longs(statement, """
                    select (select count(*) from employees), (select count(*) from users),
                           (select count(distinct role_id) from user_roles), (select count(*) from roles),
                           (select count(*) from appointments where state = 'CURRENT'),
                           (select count(*) from reporting_lines), nextval('employee_staff_no_seq')
                    """)).containsExactly(10, 8, 10, 10, 10, 9, 11);
        }
    }

    @Test
    @DisplayName("Records of the first scope survive the foundation update")
    void upgrade() throws Exception {
        try (var database = createDatabase("upgrade"); var statement = database.createStatement()) {
            migrate("upgrade", "20261221120100", "classpath:db/migration");
            statement.execute(resource("/upgrade/first-scope.sql"));
            migrate("upgrade", null, "classpath:db/migration");

            assertThat(text(statement, """
                    select string_agg(concat_ws('|', e.staff_no, e.status, e.status_effective_date, e.position_title,
                        d.code, p.private_contact, a.state, a.end_date, h.reason, l.supervisor_employee_id is not null),
                        E'\\n' order by e.staff_no)
                    from employees e
                    join departments d on d.id = e.department_id
                    join employee_private_profiles p on p.employee_id = e.id
                    join appointments a on a.employee_id = e.id
                    join employment_status_history h on h.employee_id = e.id
                    left join reporting_lines l on l.employee_id = e.id
                    """)).isEqualTo("""
                    OLD-1|ACTIVE|2025-01-06|Head|CS|012000001|CURRENT|Taken over from status ACTIVE|f
                    OLD-2|INACTIVE|2025-01-06|Lecturer|CS|012000002, two@test.example|CURRENT|Taken over from status SUSPENDED|t
                    OLD-3|SEPARATED|2026-06-30|Lecturer|CS|012000003|ENDED|2026-06-30|Taken over from status RESIGNED|f""");
            assertThat(text(statement, """
                    select string_agg(r.code, ',' order by r.code)
                    from user_roles ur join roles r on r.id = ur.role_id
                    """)).isEqualTo("HR_CONTRACT,HR_OFFICER,HR_RESTRICTED,HR_SETUP");
            assertThat(text(statement, "select category || changes::text from audit_events"))
                    .isEqualTo("BUSINESS[{\"after\": \"B\", \"field\": \"name\", \"before\": \"A\"}]");
            assertThat(text(statement, """
                    select string_agg(value, ',' order by key) from app_settings
                    where key in ('contract.reminder-lead-days', 'leave.max-backdate-days')
                    """)).as("a default moves, a value that somebody chose stays").isEqualTo("60,5");
        }
    }

    @Test
    @DisplayName("FR-HRMS-24-01 fixtures LF-HRMS-02 and 03 give 5 active, 1 inactive and 1 separated employee")
    void fixtures() throws Exception {
        try (var database = createDatabase("fixtures"); var statement = database.createStatement()) {
            migrate("fixtures", null, "classpath:db/migration");
            statement.execute(resource("/fixtures/base.sql"));
            assertThat(longs(statement, """
                    select (select count(*) from departments), (select count(*) from employees),
                           (select count(*) from users), (select count(*) from reporting_lines)
                    """)).containsExactly(2, 2, 3, 1);
            for (String name : new String[] {"01", "02", "03", "04", "07"}) {
                statement.execute(resource("/fixtures/lf-hrms-" + name + ".sql"));
            }
            assertThat(longs(statement, """
                    select count(*) filter (where status = 'ACTIVE'), count(*) filter (where status = 'INACTIVE'),
                           count(*) filter (where status = 'SEPARATED') from employees
                    """)).containsExactly(5, 1, 1);
        }
    }

    private static Connection createDatabase(String name) throws SQLException {
        try (var owner = connect("hrms"); var statement = owner.createStatement()) {
            statement.execute("create database " + name);
        }
        return connect(name);
    }

    private static Connection connect(String name) throws SQLException {
        return DriverManager.getConnection(url(name), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static String url(String name) {
        return POSTGRES.getJdbcUrl().replace("/hrms", "/" + name);
    }

    /** @param target last version to run, or null for all */
    private static void migrate(String name, String target, String... locations) {
        var flyway = Flyway.configure().dataSource(url(name), POSTGRES.getUsername(), POSTGRES.getPassword())
                .placeholders(Map.of("app_user", "hrms_app")).locations(locations);
        if (target != null) {
            flyway.target(target);
        }
        flyway.load().migrate();
    }

    private static long[] longs(Statement statement, String sql) throws SQLException {
        try (var rows = statement.executeQuery(sql)) {
            rows.next();
            long[] values = new long[rows.getMetaData().getColumnCount()];
            for (int i = 0; i < values.length; i++) {
                values[i] = rows.getLong(i + 1);
            }
            return values;
        }
    }

    private static String text(Statement statement, String sql) throws SQLException {
        try (var rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getString(1);
        }
    }

    private static String resource(String path) throws IOException {
        try (var stream = DatabaseRulesIT.class.getResourceAsStream(path)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
