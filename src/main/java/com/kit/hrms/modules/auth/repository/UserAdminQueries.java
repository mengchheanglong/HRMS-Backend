package com.kit.hrms.modules.auth.repository;

import com.kit.hrms.modules.auth.dto.RoleResponse;
import com.kit.hrms.modules.auth.entity.UserStatus;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserAdminQueries {

    private final JdbcClient jdbc;

    public UserAdminQueries(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Page<AccountRow> list(String q, List<UserStatus> statuses, List<String> roles, Pageable page) {
        StringBuilder from = new StringBuilder(" from users u where true");
        Map<String, Object> params = new HashMap<>();
        if (q != null) {
            from.append(" and (lower(u.username) like :q escape '!' or lower(u.email) like :q escape '!')");
            params.put("q", "%" + q.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%")
                    .replace("_", "!_") + "%");
        }
        if (!statuses.isEmpty()) {
            from.append(" and u.status in (:statuses)");
            params.put("statuses", statuses.stream().map(UserStatus::name).toList());
        }
        if (!roles.isEmpty()) {
            from.append("""
                     and exists (select 1 from user_roles ur join roles r on r.id = ur.role_id
                         where ur.user_id = u.id and r.code in (:roles))
                    """);
            params.put("roles", roles);
        }

        long total = jdbc.sql("select count(*)" + from).params(params).query(Long.class).single();
        String order = page.getSort().stream().map(sort -> {
            // Only static column names can enter the SQL.
            String column = switch (sort.getProperty()) {
                case "username" -> "lower(u.username)";
                case "lastLoginAt" -> "u.last_login_at";
                default -> "u.id";
            };
            return column + (sort.isAscending() ? " asc" : " desc") + " nulls last";
        }).collect(Collectors.joining(", "));
        List<AccountRow> rows = jdbc.sql("""
                select u.id, u.external_id, u.username, u.email, u.employee_id, u.status, u.locked_until, u.last_login_at, u.version
                """ + from + " order by " + order + " limit :size offset :offset")
                .params(params).param("size", page.getPageSize()).param("offset", page.getOffset())
                .query((row, index) -> {
                    OffsetDateTime locked = row.getObject("locked_until", OffsetDateTime.class);
                    OffsetDateTime lastLogin = row.getObject("last_login_at", OffsetDateTime.class);
                    return new AccountRow(row.getObject("id", UUID.class), row.getString("external_id"),
                            row.getString("username"),
                            row.getString("email"), row.getObject("employee_id", UUID.class),
                            UserStatus.valueOf(row.getString("status")), locked == null ? null : locked.toInstant(),
                            lastLogin == null ? null : lastLogin.toInstant(), row.getLong("version"));
                }).list();
        return new PageImpl<>(rows, page, total);
    }

    public Map<UUID, List<String>> rolesByUser(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("""
                select ur.user_id, r.code from user_roles ur join roles r on r.id = ur.role_id
                where ur.user_id in (:ids) order by r.code
                """).param("ids", userIds)
                .query((row, index) -> new UserRole(row.getObject("user_id", UUID.class), row.getString("code")))
                .list().stream().collect(Collectors.groupingBy(UserRole::userId,
                        Collectors.mapping(UserRole::code, Collectors.toList())));
    }

    public List<RoleResponse> roles() {
        return jdbc.sql("""
                select r.code, r.name, r.description,
                    array(select p.code from role_permissions rp join permissions p on p.id = rp.permission_id
                        where rp.role_id = r.id order by p.code) as permissions
                from roles r order by r.name, r.code
                """).query((row, index) -> new RoleResponse(row.getString("code"), row.getString("name"),
                        row.getString("description"), List.of((String[]) row.getArray("permissions").getArray())))
                .list();
    }

    public Set<String> existingRoles(Set<String> codes) {
        return jdbc.sql("select code from roles where code in (:codes)").param("codes", codes)
                .query(String.class).set();
    }

    public void replaceRoles(UUID userId, Set<String> codes, UUID actor) {
        if (codes.isEmpty()) {
            jdbc.sql("delete from user_roles where user_id = :id").param("id", userId).update();
            return;
        }
        jdbc.sql("""
                delete from user_roles where user_id = :id
                and role_id in (select id from roles where code not in (:codes))
                """)
                .param("id", userId).param("codes", codes).update();
        jdbc.sql("""
                insert into user_roles (user_id, role_id, created_by)
                select :id, id, :actor from roles where code in (:codes)
                on conflict (user_id, role_id) do nothing
                """).param("id", userId).param("actor", actor).param("codes", codes).update();
    }

    public boolean hasOtherActiveOperator(UUID userId) {
        return jdbc.sql("""
                select exists (select 1 from users u join user_roles ur on ur.user_id = u.id
                    join roles r on r.id = ur.role_id
                    where u.id <> :id and u.status = 'ACTIVE' and r.code = 'TECH_OPERATOR')
                """).param("id", userId).query(Boolean.class).single();
    }

    public void lockAccountAdministration() {
        // Serializes checks across different accounts, including simultaneous changes to the last two operators.
        jdbc.sql("select pg_advisory_xact_lock(1818332467, 137941721)")
                .query((row, index) -> Boolean.TRUE).single();
    }

    public record AccountRow(UUID id, String externalId, String username, String email, UUID employeeId, UserStatus status,
            Instant lockedUntil, Instant lastLoginAt, long version) {
    }

    private record UserRole(UUID userId, String code) {
    }
}
