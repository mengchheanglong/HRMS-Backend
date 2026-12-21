package com.kit.hrms.modules.auth.service;

import com.kit.hrms.security.AuthenticatedUser;
import com.kit.hrms.security.SessionVerifier;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Runs on every request, so changes to accounts, sessions and roles apply at once (AUTH-05). */
@Component
class UserQueries implements SessionVerifier {

    private final JdbcClient jdbc;
    private final Clock clock;

    UserQueries(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<AuthenticatedUser> verify(UUID userId, UUID sessionId) {
        return jdbc.sql("""
                select u.employee_id, u.username, u.must_change_password
                from auth_sessions s join users u on u.id = s.user_id
                where s.id = :sessionId and u.id = :userId and u.status = 'ACTIVE'
                  and s.revoked_at is null and s.expires_at > :now
                """)
                .param("sessionId", sessionId).param("userId", userId)
                .param("now", clock.instant().atOffset(ZoneOffset.UTC))
                .query((row, index) -> new AuthenticatedUser(userId, sessionId,
                        row.getObject("employee_id", UUID.class), row.getString("username"),
                        row.getBoolean("must_change_password"), Set.of()))
                .optional()
                // A second query after the first has returned its connection.
                .map(user -> new AuthenticatedUser(user.userId(), user.sessionId(), user.employeeId(),
                        user.username(), user.mustChangePassword(), permissions(userId)));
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
