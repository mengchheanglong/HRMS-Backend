package com.kit.hrms.support;

import com.kit.hrms.modules.auth.service.AuthService;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Creates fictional employees and accounts, and signs requests as them. */
@TestComponent
public class TestAccounts {

    public static final String PASSWORD = "Test-Password-2027";
    /** Low strength keeps tests fast; the encoder accepts any bcrypt strength. */
    private static final String PASSWORD_HASH = "{bcrypt}" + new BCryptPasswordEncoder(4).encode(PASSWORD);

    private final AtomicInteger sequence = new AtomicInteger();
    private final JdbcClient jdbc;
    private final AuthService authService;

    public TestAccounts(JdbcClient jdbc, AuthService authService) {
        this.jdbc = jdbc;
        this.authService = authService;
    }

    /** Signs the request as a new employee with this role. */
    public RequestPostProcessor asRole(String roleCode) {
        return as(create(roleCode));
    }

    public RequestPostProcessor as(Account account) {
        return withToken(authService.login(account.username(), PASSWORD, "test").accessToken());
    }

    public static RequestPostProcessor withToken(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }

    /** An active employee, and an active account with the role and EMPLOYEE. */
    public Account create(String roleCode) {
        UUID employeeId = createEmployee();
        UUID userId = UUID.randomUUID();
        String username = "user" + sequence.incrementAndGet();
        jdbc.sql("""
                insert into users (id, external_id, username, email, password_hash, employee_id, status, must_change_password,
                    created_at, updated_at, version)
                values (:id, :externalId, :username, :email, :hash, :employeeId, 'ACTIVE', false, now(), now(), 0)
                """).param("id", userId).param("externalId", "usr_" + username).param("username", username).param("email", username + "@test.example")
                .param("hash", PASSWORD_HASH).param("employeeId", employeeId).update();
        addRole(userId, "EMPLOYEE");
        if (!roleCode.equals("EMPLOYEE")) {
            addRole(userId, roleCode);
        }
        return new Account(userId, employeeId, username);
    }

    public void addRole(UUID userId, String roleCode) {
        jdbc.sql("insert into user_roles (user_id, role_id) select :userId, id from roles where code = :code")
                .param("userId", userId).param("code", roleCode).update();
    }

    /** Registered and active, without a unit, a position or a supervisor. */
    public UUID createEmployee() {
        UUID id = UUID.randomUUID();
        int number = sequence.incrementAndGet();
        jdbc.sql("""
                insert into employees (id, external_id, staff_no, full_name, hire_date, record_state, status,
                    status_effective_date, created_at, updated_at, version)
                values (:id, :externalId, :staffNo, :name, date '2026-01-05', 'REGISTERED', 'ACTIVE',
                    date '2026-01-05', now(), now(), 0)
                """).param("id", id).param("externalId", "emp_test" + number).param("staffNo", "TST-" + number)
                .param("name", "Test Person " + number).update();
        return id;
    }

    public void setStatus(UUID employeeId, String status) {
        jdbc.sql("update employees set status = :status where id = :id").param("status", status)
                .param("id", employeeId).update();
    }

    /** Ends the open line, if there is one, and starts a new one. */
    public void reportsTo(UUID employeeId, UUID supervisorEmployeeId) {
        jdbc.sql("update reporting_lines set ended_on = date '2026-12-23' where employee_id = :id and ended_on is null")
                .param("id", employeeId).update();
        jdbc.sql("""
                insert into reporting_lines (id, employee_id, supervisor_employee_id, started_on,
                    created_at, updated_at, version)
                values (:id, :employeeId, :supervisorId, date '2026-01-05', now(), now(), 0)
                """).param("id", UUID.randomUUID()).param("employeeId", employeeId)
                .param("supervisorId", supervisorEmployeeId).update();
    }

    public UUID createDepartment() {
        UUID id = UUID.randomUUID();
        int number = sequence.incrementAndGet();
        jdbc.sql("""
                insert into departments (id, external_id, code, name, created_at, updated_at, version)
                values (:id, :externalId, :code, :name, now(), now(), 0)
                """).param("id", id).param("externalId", "org_test" + number).param("code", "T" + number)
                .param("name", "Test Unit " + number).update();
        return id;
    }

    public UUID createPosition() {
        UUID id = UUID.randomUUID();
        int number = sequence.incrementAndGet();
        jdbc.sql("""
                insert into positions (id, code, title, created_at, updated_at, version)
                values (:id, :code, :title, now(), now(), 0)
                """).param("id", id).param("code", "P" + number).param("title", "Position " + number).update();
        return id;
    }

    public record Account(UUID userId, UUID employeeId, String username) {
    }
}
