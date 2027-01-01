package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FieldErrorDetail;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.modules.auth.dto.CreateUserRequest;
import com.kit.hrms.modules.auth.dto.CreateUserResponse;
import com.kit.hrms.modules.auth.dto.ResetPasswordResponse;
import com.kit.hrms.modules.auth.dto.RoleResponse;
import com.kit.hrms.modules.auth.dto.UpdateRolesRequest;
import com.kit.hrms.modules.auth.dto.UpdateUserRequest;
import com.kit.hrms.modules.auth.dto.UserResponse;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.repository.AuthSessionRepository;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.modules.organization.api.OrganizationLookup;
import com.kit.hrms.security.CurrentUser;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Account management and role assignment (XR-HRMS-01, 02, 10). */
@Service
public class UserAdminService {

    private static final Set<String> HR_ADD_ON_ROLES = Set.of("HR_CONTRACT", "HR_RESTRICTED", "HR_SETUP");
    private static final String HR_OFFICER = "HR_OFFICER";
    private static final String TECH_OPERATOR = "TECH_OPERATOR";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAccountRepository users;
    private final UserQueries userQueries;
    private final EmployeeLookup employeeLookup;
    private final OrganizationLookup organizationLookup;
    private final PasswordEncoder passwordEncoder;
    private final AuditRecorder audit;
    private final CurrentUser currentUser;
    private final ExternalIds externalIds;
    private final JdbcClient jdbc;
    private final Clock clock;

    public UserAdminService(
            UserAccountRepository users,
            UserQueries userQueries,
            EmployeeLookup employeeLookup,
            OrganizationLookup organizationLookup,
            PasswordEncoder passwordEncoder,
            AuditRecorder audit,
            CurrentUser currentUser,
            ExternalIds externalIds,
            JdbcClient jdbc,
            Clock clock) {
        this.users = users;
        this.userQueries = userQueries;
        this.employeeLookup = employeeLookup;
        this.organizationLookup = organizationLookup;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.currentUser = currentUser;
        this.externalIds = externalIds;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PagedResponse<UserResponse> list(String q, UserStatus status, String role, Pageable pageable) {
        String searchPattern = (q != null && q.trim().length() >= 2) ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%" : null;
        String statusStr = status == null ? null : status.name();
        String roleStr = (role == null || role.isBlank()) ? null : role.trim();

        String where = """
                where (cast(:q as varchar) is null or lower(u.username) like :q or lower(u.email) like :q)
                  and (cast(:status as varchar) is null or u.status = :status)
                  and (cast(:role as varchar) is null or exists (
                      select 1 from user_roles ur join roles r on r.id = ur.role_id
                      where ur.user_id = u.id and r.code = :role
                  ))
                """;

        long total = jdbc.sql("select count(*) from users u " + where)
                .param("q", searchPattern)
                .param("status", statusStr)
                .param("role", roleStr)
                .query(Long.class)
                .single();

        String orderBy = resolveOrderBy(pageable.getSort());
        List<UserRow> rows = jdbc.sql("""
                select u.id, u.external_id, u.username, u.email, u.employee_id, u.status,
                       u.locked_until, u.last_login_at, u.version
                from users u
                """ + where + " order by " + orderBy + ", u.id asc limit :limit offset :offset")
                .param("q", searchPattern)
                .param("status", statusStr)
                .param("role", roleStr)
                .param("limit", pageable.getPageSize())
                .param("offset", pageable.getOffset())
                .query((rs, i) -> {
                    OffsetDateTime locked = rs.getObject("locked_until", OffsetDateTime.class);
                    OffsetDateTime lastLogin = rs.getObject("last_login_at", OffsetDateTime.class);
                    return new UserRow(
                            rs.getObject("id", UUID.class),
                            rs.getString("external_id"),
                            rs.getString("username"),
                            rs.getString("email"),
                            rs.getObject("employee_id", UUID.class),
                            UserStatus.valueOf(rs.getString("status")),
                            locked == null ? null : locked.toInstant(),
                            lastLogin == null ? null : lastLogin.toInstant(),
                            rs.getLong("version"));
                })
                .list();

        Set<UUID> empIds = new HashSet<>();
        for (UserRow row : rows) {
            if (row.employeeId() != null) {
                empIds.add(row.employeeId());
            }
        }
        Map<UUID, EmployeeRef> empMap = employeeLookup.getAll(empIds);
        Map<UUID, String> deptNames = new HashMap<>();

        List<UserResponse> items = rows.stream()
                .map(row -> new UserResponse(
                        row.id(),
                        row.externalId(),
                        row.username(),
                        row.email(),
                        toEmployeeSummary(row.employeeId(), empMap, deptNames),
                        userQueries.roles(row.id()),
                        row.status(),
                        row.lockedUntil(),
                        row.lastLoginAt(),
                        row.version()))
                .toList();

        return PagedResponse.of(new PageImpl<>(items, pageable, total));
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        UserAccount account = users.findById(id).orElseThrow(ResourceNotFoundException::new);
        return toResponse(account);
    }

    @Transactional
    public CreateUserResponse create(CreateUserRequest req) {
        validateRoles(req.roles());
        checkUniqueUsernameAndEmail(req.username(), req.email(), null);
        if (req.employeeId() != null) {
            employeeLookup.get(req.employeeId());
            if (users.findByEmployeeId(req.employeeId()).isPresent()) {
                throw new AppException(AuthErrorCode.EMPLOYEE_ALREADY_LINKED);
            }
        }

        String tempPassword = generateTemporaryPassword();
        UserAccount account = new UserAccount(
                externalIds.next(ExternalIdType.USER),
                req.username().trim(),
                req.email().trim().toLowerCase(Locale.ROOT),
                passwordEncoder.encode(tempPassword),
                req.employeeId());
        account = users.saveAndFlush(account);
        replaceRoles(account.getId(), req.roles());

        audit.record(AuditEntry.technical("auth.user_created", "USER", account.getId(), account.getEmployeeId(),
                new FieldChange("username", null, account.getUsername()),
                new FieldChange("roles", null, List.copyOf(req.roles()))));

        return new CreateUserResponse(toResponse(account), tempPassword);
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest req) {
        UserAccount account = users.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (!Objects.equals(account.getVersion(), req.version())) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        boolean isSelf = currentUser.userId().equals(id);
        if (isSelf && !Objects.equals(account.getEmployeeId(), req.employeeId())) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN,
                    "You cannot change your own employee link.");
        }
        checkUniqueUsernameAndEmail(req.username(), req.email(), id);
        if (req.employeeId() != null && !req.employeeId().equals(account.getEmployeeId())) {
            employeeLookup.get(req.employeeId());
            users.findByEmployeeId(req.employeeId())
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new AppException(AuthErrorCode.EMPLOYEE_ALREADY_LINKED);
                    });
        }

        String oldUsername = account.getUsername();
        UUID oldEmployee = account.getEmployeeId();
        account.updateDetails(req.username().trim(), req.email().trim().toLowerCase(Locale.ROOT), req.employeeId());
        account = users.saveAndFlush(account);

        audit.record(AuditEntry.technical("auth.user_updated", "USER", account.getId(), account.getEmployeeId(),
                new FieldChange("username", oldUsername, account.getUsername()),
                new FieldChange("employeeId", oldEmployee, account.getEmployeeId())));
        return toResponse(account);
    }

    @Transactional
    public UserResponse deactivate(UUID id) {
        if (currentUser.userId().equals(id)) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN, "You cannot deactivate your own account.");
        }
        UserAccount account = users.findById(id).orElseThrow(ResourceNotFoundException::new);
        if (account.getStatus() == UserStatus.DEACTIVATED) {
            return toResponse(account);
        }
        if (userQueries.roles(id).contains(TECH_OPERATOR) && countActiveOperators() <= 1) {
            throw new AppException(AuthErrorCode.LAST_OPERATOR);
        }
        account.deactivate();
        account = users.saveAndFlush(account);
        revokeAllSessions(id, "ACCOUNT_DEACTIVATED");

        audit.record(AuditEntry.technical("auth.user_deactivated", "USER", account.getId(), account.getEmployeeId(),
                new FieldChange("status", UserStatus.ACTIVE.name(), UserStatus.DEACTIVATED.name())));
        return toResponse(account);
    }

    @Transactional
    public UserResponse activate(UUID id) {
        UserAccount account = users.findById(id).orElseThrow(ResourceNotFoundException::new);
        account.activate();
        account = users.saveAndFlush(account);

        audit.record(AuditEntry.technical("auth.user_activated", "USER", account.getId(), account.getEmployeeId(),
                new FieldChange("status", UserStatus.DEACTIVATED.name(), UserStatus.ACTIVE.name())));
        return toResponse(account);
    }

    @Transactional
    public ResetPasswordResponse resetPassword(UUID id) {
        if (currentUser.userId().equals(id)) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN,
                    "Use change password to update your own password.");
        }
        UserAccount account = users.findById(id).orElseThrow(ResourceNotFoundException::new);
        String tempPassword = generateTemporaryPassword();
        account.resetPassword(passwordEncoder.encode(tempPassword));
        account = users.saveAndFlush(account);
        revokeAllSessions(id, "PASSWORD_RESET");

        audit.record(AuditEntry.technical("auth.password_reset", "USER", account.getId(), account.getEmployeeId()));
        return new ResetPasswordResponse(toResponse(account), tempPassword);
    }

    @Transactional
    public UserResponse updateRoles(UUID id, UpdateRolesRequest req) {
        if (currentUser.userId().equals(id)) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN, "You cannot change your own roles.");
        }
        UserAccount account = users.findById(id).orElseThrow(ResourceNotFoundException::new);
        validateRoles(req.roles());
        List<String> oldRoles = userQueries.roles(id);
        if (account.getStatus() == UserStatus.ACTIVE
                && oldRoles.contains(TECH_OPERATOR)
                && !req.roles().contains(TECH_OPERATOR)
                && countActiveOperators() <= 1) {
            throw new AppException(AuthErrorCode.LAST_OPERATOR);
        }

        replaceRoles(id, req.roles());
        audit.record(AuditEntry.technical("auth.roles_updated", "USER", account.getId(), account.getEmployeeId(),
                new FieldChange("roles", oldRoles, List.copyOf(req.roles()))));
        return toResponse(account);
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles() {
        List<RoleMeta> metas = jdbc.sql("select id, code, name, description from roles order by code asc")
                .query((rs, i) -> new RoleMeta(
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getString("name"),
                        rs.getString("description")))
                .list();

        Map<UUID, List<String>> permsByRole = new LinkedHashMap<>();
        jdbc.sql("""
                select rp.role_id, p.code
                from role_permissions rp join permissions p on p.id = rp.permission_id
                order by p.code asc
                """).query((rs, i) -> Map.entry(rs.getObject("role_id", UUID.class), rs.getString("code")))
                .list()
                .forEach(e -> permsByRole.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue()));

        return metas.stream()
                .map(m -> new RoleResponse(m.code(), m.name(), m.description(),
                        List.copyOf(permsByRole.getOrDefault(m.id(), List.of()))))
                .toList();
    }

    private void validateRoles(Set<String> roleCodes) {
        Set<String> known = jdbc.sql("select code from roles").query(String.class).set();
        for (String code : roleCodes) {
            if (!known.contains(code)) {
                throw new AppException(CommonErrorCode.VALIDATION_FAILED, "Unknown role: " + code,
                        List.of(new FieldErrorDetail("roles", "UNKNOWN_ROLE", "Unknown role: " + code)));
            }
        }
        boolean hasAddOn = roleCodes.stream().anyMatch(HR_ADD_ON_ROLES::contains);
        if (hasAddOn && !roleCodes.contains(HR_OFFICER)) {
            throw new AppException(AuthErrorCode.ROLE_COMBINATION_INVALID);
        }
    }

    private void checkUniqueUsernameAndEmail(String username, String email, UUID excludeUserId) {
        Integer usernameDup = jdbc.sql("""
                select count(*) from users
                where lower(username) = lower(:username) and (cast(:exclude as uuid) is null or id <> :exclude)
                """).param("username", username.trim()).param("exclude", excludeUserId).query(Integer.class).single();
        if (usernameDup > 0) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Username already exists.",
                    List.of(new FieldErrorDetail("username", "DUPLICATE", "Username already exists.")));
        }
        Integer emailDup = jdbc.sql("""
                select count(*) from users
                where lower(email) = lower(:email) and (cast(:exclude as uuid) is null or id <> :exclude)
                """).param("email", email.trim()).param("exclude", excludeUserId).query(Integer.class).single();
        if (emailDup > 0) {
            throw new AppException(CommonErrorCode.DUPLICATE, "Email already exists.",
                    List.of(new FieldErrorDetail("email", "DUPLICATE", "Email already exists.")));
        }
    }

    private void replaceRoles(UUID userId, Set<String> roleCodes) {
        jdbc.sql("delete from user_roles where user_id = :userId").param("userId", userId).update();
        UUID actorId = currentUser.findUserId().orElse(null);
        for (String code : roleCodes) {
            jdbc.sql("""
                    insert into user_roles (user_id, role_id, created_at, created_by)
                    select :userId, id, now(), :actorId from roles where code = :code
                    """).param("userId", userId).param("actorId", actorId).param("code", code).update();
        }
    }

    private void revokeAllSessions(UUID userId, String reason) {
        jdbc.sql("""
                update auth_sessions
                set revoked_at = :now, revoked_reason = :reason, updated_at = :now, version = version + 1
                where user_id = :userId and revoked_at is null
                """)
                .param("now", clock.instant().atOffset(java.time.ZoneOffset.UTC))
                .param("reason", reason)
                .param("userId", userId)
                .update();
    }

    private long countActiveOperators() {
        return jdbc.sql("""
                select count(distinct u.id) from users u
                join user_roles ur on ur.user_id = u.id
                join roles r on r.id = ur.role_id
                where u.status = 'ACTIVE' and r.code = 'TECH_OPERATOR'
                """).query(Long.class).single();
    }

    private UserResponse toResponse(UserAccount account) {
        EmployeeSummary summary = null;
        if (account.getEmployeeId() != null) {
            EmployeeRef emp = employeeLookup.get(account.getEmployeeId());
            String deptName = emp.departmentId() == null ? null
                    : organizationLookup.getDepartment(emp.departmentId()).name();
            summary = new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), deptName, emp.positionTitle());
        }
        return new UserResponse(
                account.getId(),
                account.getExternalId(),
                account.getUsername(),
                account.getEmail(),
                summary,
                userQueries.roles(account.getId()),
                account.getStatus(),
                account.getLockedUntil(),
                account.getLastLoginAt(),
                account.getVersion());
    }

    private EmployeeSummary toEmployeeSummary(UUID employeeId, Map<UUID, EmployeeRef> empMap,
            Map<UUID, String> deptNames) {
        if (employeeId == null) {
            return null;
        }
        EmployeeRef emp = empMap.get(employeeId);
        if (emp == null) {
            return null;
        }
        String deptName = emp.departmentId() == null ? null
                : deptNames.computeIfAbsent(emp.departmentId(), id -> organizationLookup.getDepartment(id).name());
        return new EmployeeSummary(emp.id(), emp.staffNo(), emp.fullName(), deptName, emp.positionTitle());
    }

    private static String resolveOrderBy(Sort sort) {
        for (Sort.Order order : sort) {
            if ("username".equals(order.getProperty())) {
                return "lower(u.username) " + (order.isDescending() ? "desc" : "asc");
            }
            if ("lastLoginAt".equals(order.getProperty())) {
                return "u.last_login_at " + (order.isDescending() ? "desc nulls last" : "asc nulls first");
            }
        }
        return "lower(u.username) asc";
    }

    private static String generateTemporaryPassword() {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        return "Tmp-" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record UserRow(UUID id, String externalId, String username, String email, UUID employeeId,
            UserStatus status, Instant lockedUntil, Instant lastLoginAt, long version) {
    }

    private record RoleMeta(UUID id, String code, String name, String description) {
    }
}
