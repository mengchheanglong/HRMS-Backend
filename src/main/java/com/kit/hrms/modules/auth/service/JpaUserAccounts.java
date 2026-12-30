package com.kit.hrms.modules.auth.service;

import com.kit.hrms.modules.auth.api.UserAccounts;
import com.kit.hrms.modules.auth.api.UserRef;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class JpaUserAccounts implements UserAccounts {

    private final UserAccountRepository users;
    private final JdbcClient jdbc;
    private final UserAdministration administration;

    JpaUserAccounts(UserAccountRepository users, JdbcClient jdbc, UserAdministration administration) {
        this.users = users;
        this.jdbc = jdbc;
        this.administration = administration;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserRef> findByEmployeeId(UUID employeeId) {
        return users.findByEmployeeId(employeeId).map(user -> new UserRef(user.getId(), user.getExternalId(), user.getUsername(),
                user.getEmployeeId(), user.getStatus() == UserStatus.ACTIVE));
    }

    @Override
    public boolean hasRole(UUID employeeId, String roleCode) {
        return jdbc.sql("""
                select exists (select 1 from users u
                    join user_roles ur on ur.user_id = u.id
                    join roles r on r.id = ur.role_id
                    where u.employee_id = :employeeId and u.status = 'ACTIVE' and r.code = :role)
                """).param("employeeId", employeeId).param("role", roleCode).query(Boolean.class).single();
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
    public void deactivateByEmployeeId(UUID employeeId, String reasonCategory) {
        administration.deactivateByEmployeeId(employeeId, reasonCategory);
    }
}
