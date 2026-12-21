package com.kit.hrms.support;

import com.kit.hrms.modules.auth.service.AuthService;
import java.time.LocalDate;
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

    /** An employee without an assignment, and an active account with the role and EMPLOYEE. */
    public Account create(String roleCode) {
        UUID employeeId = createEmployee();
        UUID userId = UUID.randomUUID();
        String username = "user" + sequence.incrementAndGet();
        jdbc.sql("""
                insert into users (id, username, email, password_hash, employee_id, status, must_change_password,
                    created_at, updated_at, version)
                values (:id, :username, :email, :hash, :employeeId, 'ACTIVE', false, now(), now(), 0)
                """).param("id", userId).param("username", username).param("email", username + "@test.example")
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

    public UUID createEmployee() {
        UUID id = UUID.randomUUID();
        int number = sequence.incrementAndGet();
        jdbc.sql("""
                insert into employees (id, staff_no, full_name, phone, hire_date, employment_type, status,
                    created_at, updated_at, version)
                values (:id, :staffNo, :name, '012000000', date '2026-01-05', 'FULL_TIME', 'ACTIVE', now(), now(), 0)
                """).param("id", id).param("staffNo", "TST-" + number).param("name", "Test Person " + number).update();
        return id;
    }

    public UUID createDepartment(UUID managerEmployeeId) {
        UUID id = UUID.randomUUID();
        int number = sequence.incrementAndGet();
        jdbc.sql("""
                insert into departments (id, code, name, manager_employee_id, created_at, updated_at, version)
                values (:id, :code, :name, :manager, now(), now(), 0)
                """).param("id", id).param("code", "T" + number).param("name", "Test Department " + number)
                .param("manager", managerEmployeeId).update();
        return id;
    }

    public void assign(UUID employeeId, UUID departmentId, LocalDate from, LocalDate to) {
        UUID positionId = UUID.randomUUID();
        jdbc.sql("""
                insert into positions (id, department_id, title, created_at, updated_at, version)
                values (:id, :departmentId, :title, now(), now(), 0)
                """).param("id", positionId).param("departmentId", departmentId)
                .param("title", "Position " + sequence.incrementAndGet()).update();
        jdbc.sql("""
                insert into employee_assignments (id, employee_id, department_id, position_id, effective_from,
                    effective_to, created_at, updated_at, version)
                values (:id, :employeeId, :departmentId, :positionId, :from, :to, now(), now(), 0)
                """).param("id", UUID.randomUUID()).param("employeeId", employeeId)
                .param("departmentId", departmentId).param("positionId", positionId).param("from", from)
                .param("to", to).update();
    }

    public record Account(UUID userId, UUID employeeId, String username) {
    }
}
