package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.auth.api.UserRef;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.repository.AuthSessionRepository;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class JpaUserAccounts implements UserAccounts {

    private final UserAccountRepository users;
    private final AuthSessionRepository sessions;
    private final JdbcClient jdbc;
    private final AuditRecorder audit;
    private final Clock clock;

    JpaUserAccounts(UserAccountRepository users, AuthSessionRepository sessions, JdbcClient jdbc, AuditRecorder audit,
            Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserRef> findByEmployeeId(UUID employeeId) {
        return users.findByEmployeeId(employeeId).map(user -> new UserRef(user.getId(), user.getUsername(),
                user.getEmployeeId(), user.getStatus() == UserStatus.ACTIVE));
    }

    @Override
    public Set<UUID> findActiveUserIdsWithPermission(String permission) {
        return jdbc.sql("""
                select distinct u.id from users u
                join user_roles ur on ur.user_id = u.id
                join role_permissions rp on rp.role_id = ur.role_id
                join permissions p on p.id = rp.permission_id
                where u.status = 'ACTIVE' and p.code = :permission
                """).param("permission", permission).query(UUID.class).set();
    }

    @Override
    @Transactional
    public void deactivateByEmployeeId(UUID employeeId, String reason) {
        users.findByEmployeeId(employeeId).filter(user -> user.getStatus() == UserStatus.ACTIVE).ifPresent(user -> {
            user.deactivate();
            audit.record(new AuditEntry("auth.user-deactivated", "user", user.getId(), employeeId,
                    Map.of("status", UserStatus.ACTIVE), Map.of("status", UserStatus.DEACTIVATED), reason));
            sessions.revokeAll(user.getId(), null, "DEACTIVATED", clock.instant());
        });
    }
}
