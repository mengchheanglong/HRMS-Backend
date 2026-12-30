package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.FieldErrorDetail;
import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.modules.auth.dto.CreateUserRequest;
import com.kit.hrms.modules.auth.dto.CreateUserResponse;
import com.kit.hrms.modules.auth.dto.ResetPasswordResponse;
import com.kit.hrms.modules.auth.dto.RoleResponse;
import com.kit.hrms.modules.auth.dto.UpdateUserRequest;
import com.kit.hrms.modules.auth.dto.UserResponse;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.repository.AuthSessionRepository;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import com.kit.hrms.modules.auth.repository.UserAdminQueries;
import com.kit.hrms.modules.auth.repository.UserAdminQueries.AccountRow;
import com.kit.hrms.modules.employee.api.EmployeeLookup;
import com.kit.hrms.modules.employee.api.EmployeeRef;
import com.kit.hrms.security.CurrentUser;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAdministration {

    private static final String TECH_OPERATOR = "TECH_OPERATOR";
    private static final String HR_OFFICER = "HR_OFFICER";
    private static final Set<String> HR_ADD_ONS = Set.of("HR_CONTRACT", "HR_RESTRICTED", "HR_SETUP");

    private final UserAccountRepository users;
    private final AuthSessionRepository sessions;
    private final UserAdminQueries admin;
    private final CurrentUser currentUser;
    private final UserQueries queries;
    private final EmployeeLookup employees;
    private final CurrentUserService profiles;
    private final AuditRecorder audit;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final ExternalIds externalIds;

    UserAdministration(UserAccountRepository users, AuthSessionRepository sessions, UserAdminQueries admin,
            CurrentUser currentUser, UserQueries queries, EmployeeLookup employees, CurrentUserService profiles,
            AuditRecorder audit, PasswordEncoder passwords, Clock clock, ExternalIds externalIds) {
        this.users = users;
        this.sessions = sessions;
        this.admin = admin;
        this.currentUser = currentUser;
        this.queries = queries;
        this.employees = employees;
        this.profiles = profiles;
        this.audit = audit;
        this.passwords = passwords;
        this.clock = clock;
        this.externalIds = externalIds;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<UserResponse> list(String q, List<UserStatus> status, List<String> roles, Pageable pageable) {
        String search = q == null ? null : q.strip();
        if (search != null && search.codePointCount(0, search.length()) < 2) {
            throw fieldError(CommonErrorCode.VALIDATION_FAILED, "q", "Enter at least two characters.");
        }
        Page<AccountRow> page = admin.list(search, status, roles, pageable);
        Map<UUID, List<String>> userRoles = admin.rolesByUser(page.stream().map(AccountRow::id).toList());
        Map<UUID, EmployeeRef> people = employees.getAll(page.stream().map(AccountRow::employeeId)
                .filter(Objects::nonNull).distinct().toList());
        return page.map(row -> new UserResponse(row.id(), row.externalId(), row.username(), row.email(),
                row.employeeId() == null ? null : listEmployee(people.get(row.employeeId())),
                userRoles.getOrDefault(row.id(), List.of()), row.status(), row.lockedUntil(), row.lastLoginAt(),
                row.version()));
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return response(users.findById(id).orElseThrow(ResourceNotFoundException::new));
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> roles() {
        return admin.roles();
    }

    @Transactional
    public CreateUserResponse create(CreateUserRequest request) {
        admin.lockAccountAdministration();
        validateProfile(null, request.username(), request.email(), request.employeeId());
        Set<String> roles = request.roles();
        validateRoles(roles);
        String password = "!" + RefreshTokens.create();
        UserAccount user = users.saveAndFlush(new UserAccount(externalIds.next(ExternalIdType.USER), request.username(),
                request.email(), passwords.encode(password), request.employeeId()));
        admin.replaceRoles(user.getId(), roles, currentUser.userId());
        audit.record(AuditEntry.technical("auth.user-created", "user", user.getId(), user.getEmployeeId(),
                new FieldChange("roles", null, queries.roles(user.getId()))));
        return new CreateUserResponse(response(user), password);
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest request) {
        admin.lockAccountAdministration();
        UserAccount user = lockUser(id);
        if (!user.getVersion().equals(request.version())) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }
        if (!Objects.equals(user.getEmployeeId(), request.employeeId())) {
            requireOtherUser(id);
        }
        validateProfile(id, request.username(), request.email(), request.employeeId());
        List<FieldChange> changed = Stream.of(
                change("username", user.getUsername(), request.username()),
                change("email", user.getEmail(), request.email()),
                change("employeeId", user.getEmployeeId(), request.employeeId()))
                .filter(Objects::nonNull).toList();
        user.updateProfile(request.username(), request.email(), request.employeeId());
        users.flush();
        audit.record(new AuditEntry(AuditCategory.TECHNICAL, "auth.user-updated", "user", id,
                null, user.getEmployeeId(), AuditOutcome.SUCCESS, changed, null));
        return response(user);
    }

    @Transactional
    public UserResponse activate(UUID id) {
        admin.lockAccountAdministration();
        UserAccount user = lockUser(id);
        requireStatus(user, UserStatus.DEACTIVATED);
        user.activate();
        users.flush();
        auditStatus(user, UserStatus.DEACTIVATED, "auth.user-activated", null);
        return response(user);
    }

    @Transactional
    public UserResponse deactivate(UUID id) {
        requireOtherUser(id);
        admin.lockAccountAdministration();
        UserAccount user = lockUser(id);
        requireStatus(user, UserStatus.ACTIVE);
        deactivate(user, null);
        return response(user);
    }

    @Transactional
    public void deactivateByEmployeeId(UUID employeeId, String reason) {
        admin.lockAccountAdministration();
        users.findByEmployeeId(employeeId).map(UserAccount::getId).flatMap(users::findForUpdate)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .ifPresent(user -> deactivate(user, reason));
    }

    @Transactional
    public ResetPasswordResponse resetPassword(UUID id) {
        UserAccount user = lockUser(id);
        String password = "!" + RefreshTokens.create();
        user.resetPassword(passwords.encode(password));
        sessions.revokeAll(id, null, "PASSWORD_RESET", clock.instant());
        audit.record(AuditEntry.technical("auth.password-reset", "user", id, user.getEmployeeId()));
        return new ResetPasswordResponse(response(user), password);
    }

    @Transactional
    public UserResponse replaceRoles(UUID id, Set<String> roles) {
        requireOtherUser(id);
        admin.lockAccountAdministration();
        UserAccount user = lockUser(id);
        validateRoles(roles);
        List<String> before = queries.roles(id);
        if (!roles.contains(TECH_OPERATOR)) {
            preserveOperator(user, before);
        }
        if (!roles.equals(Set.copyOf(before))) {
            admin.replaceRoles(id, roles, currentUser.userId());
            auditRoles(user, before);
        }
        return response(user);
    }

    private void deactivate(UserAccount user, String reason) {
        preserveOperator(user, queries.roles(user.getId()));
        user.deactivate();
        sessions.revokeAll(user.getId(), null, "DEACTIVATED", clock.instant());
        auditStatus(user, UserStatus.ACTIVE, "auth.user-deactivated", reason);
    }

    private void preserveOperator(UserAccount user, List<String> roles) {
        if (user.getStatus() == UserStatus.ACTIVE && roles.contains(TECH_OPERATOR)
                && !admin.hasOtherActiveOperator(user.getId())) {
            throw new AppException(AuthErrorCode.LAST_OPERATOR);
        }
    }

    private void validateProfile(UUID id, String username, String email, UUID employeeId) {
        users.findByUsernameIgnoreCase(username).filter(user -> !user.getId().equals(id)).ifPresent(user -> {
            throw fieldError(CommonErrorCode.DUPLICATE, "username", "This username is already in use.");
        });
        users.findByEmailIgnoreCase(email).filter(user -> !user.getId().equals(id)).ifPresent(user -> {
            throw fieldError(CommonErrorCode.DUPLICATE, "email", "This email is already in use.");
        });
        if (employeeId != null) {
            try {
                employees.get(employeeId);
            } catch (ResourceNotFoundException ex) {
                throw fieldError(CommonErrorCode.VALIDATION_FAILED, "employeeId", "Choose an existing employee.");
            }
            users.findByEmployeeId(employeeId).filter(user -> !user.getId().equals(id)).ifPresent(user -> {
                throw fieldError(AuthErrorCode.EMPLOYEE_ALREADY_LINKED, "employeeId",
                        AuthErrorCode.EMPLOYEE_ALREADY_LINKED.defaultMessage());
            });
        }
    }

    private void validateRoles(Set<String> roles) {
        if (!roles.isEmpty() && !admin.existingRoles(roles).equals(roles)) {
            throw fieldError(CommonErrorCode.VALIDATION_FAILED, "roles", "Choose only roles from the role list.");
        }
        if (!roles.contains(HR_OFFICER) && roles.stream().anyMatch(HR_ADD_ONS::contains)) {
            throw fieldError(AuthErrorCode.ROLE_COMBINATION_INVALID, "roles",
                    AuthErrorCode.ROLE_COMBINATION_INVALID.defaultMessage());
        }
    }

    private void requireOtherUser(UUID id) {
        if (id.equals(currentUser.userId())) {
            throw new AppException(CommonErrorCode.SELF_ACTION_FORBIDDEN);
        }
    }

    private static void requireStatus(UserAccount user, UserStatus status) {
        if (user.getStatus() != status) {
            throw new AppException(CommonErrorCode.INVALID_STATE);
        }
    }

    private UserAccount lockUser(UUID id) {
        return users.findForUpdate(id).orElseThrow(ResourceNotFoundException::new);
    }

    private UserResponse response(UserAccount user) {
        UUID employeeId = user.getEmployeeId();
        return new UserResponse(user.getId(), user.getExternalId(), user.getUsername(), user.getEmail(),
                employeeId == null ? null : profiles.summary(employeeId), queries.roles(user.getId()), user.getStatus(),
                user.getLockedUntil(), user.getLastLoginAt(), user.getVersion());
    }

    private void auditStatus(UserAccount user, UserStatus before, String action, String reason) {
        audit.record(new AuditEntry(AuditCategory.TECHNICAL, action, "user", user.getId(), null, user.getEmployeeId(),
                AuditOutcome.SUCCESS, List.of(new FieldChange("status", before, user.getStatus())), reason));
    }

    private void auditRoles(UserAccount user, List<String> before) {
        audit.record(AuditEntry.technical("auth.roles-changed", "user", user.getId(), user.getEmployeeId(),
                new FieldChange("roles", before, queries.roles(user.getId()))));
    }

    private static FieldChange change(String field, Object before, Object after) {
        return Objects.equals(before, after) ? null : FieldChange.nameOnly(field);
    }

    private static EmployeeSummary listEmployee(EmployeeRef employee) {
        return employee == null ? null : new EmployeeSummary(employee.id(), employee.staffNo(), employee.fullName(),
                null, employee.positionTitle());
    }

    private static AppException fieldError(ErrorCode code, String field, String message) {
        return new AppException(code, code.defaultMessage(), List.of(new FieldErrorDetail(field, code.name(), message)));
    }
}
