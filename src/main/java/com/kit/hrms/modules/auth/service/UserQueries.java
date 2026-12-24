package com.kit.hrms.modules.auth.service;

import com.kit.hrms.modules.administration.api.AppSettings;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.SessionVerifier;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Runs on every request, so changes to accounts, roles and employment apply at once (XR-HRMS-03). */
@Component
class UserQueries implements SessionVerifier {

    private final JdbcClient jdbc;
    private final EmployeeLookup employees;
    private final AppSettings settings;
    private final Clock clock;

    UserQueries(JdbcClient jdbc, EmployeeLookup employees, AppSettings settings, Clock clock) {
        this.jdbc = jdbc;
        this.employees = employees;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public Optional<AuthenticatedUser> verify(UUID userId, UUID sessionId, boolean activity) {
        Optional<AuthenticatedUser> found = jdbc.sql("""
                select u.employee_id, u.username, u.must_change_password
                from auth_sessions s join users u on u.id = s.user_id
                where s.id = :sessionId and u.id = :userId and u.status = 'ACTIVE'
                  and s.revoked_at is null and s.expires_at > :now
                """)
                .param("sessionId", sessionId).param("userId", userId)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC))
                .query((row, index) -> new AuthenticatedUser(userId, sessionId,
                        row.getObject("employee_id", UUID.class), row.getString("username"),
                        row.getBoolean("must_change_password"), true, Set.of()))
                .optional();
        if (activity && found.isPresent()) {
            extend(sessionId);
        }
        return found.map(user -> new AuthenticatedUser(user.userId(), user.sessionId(), user.employeeId(),
                        user.username(), user.mustChangePassword(), employmentActive(user.employeeId()),
                        permissions(userId)));
    }

    /** How long a session lasts without activity (POL-HRMS-23). */
    Duration inactivity() {
        return Duration.ofMinutes(settings.getInt("session.inactivity-minutes"));
    }

    private void extend(UUID sessionId) {
        jdbc.sql("update auth_sessions set expires_at = :expiresAt where id = :id and revoked_at is null")
                .param("expiresAt", clock.instant().plus(inactivity()).atOffset(ZoneOffset.UTC))
                .param("id", sessionId).update();
    }

    private boolean employmentActive(UUID employeeId) {
        return employeeId == null || employees.get(employeeId).status() == EmployeeStatus.ACTIVE;
    }

    List<String> roles(UUID userId) {
        return jdbc.sql("""
                select r.code from user_roles ur join roles r on r.id = ur.role_id
                where ur.user_id = :userId order by r.code
                """).param("userId", userId).query(String.class).list();
    }

    private Set<String> permissions(UUID userId) {
        return jdbc.sql("""
                select distinct p.code from user_roles ur
                join role_permissions rp on rp.role_id = ur.role_id
                join permissions p on p.id = rp.permission_id
                where ur.user_id = :userId
                """).param("userId", userId).query(String.class).set();
    }
}
