package com.kit.hrms.support;

import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.Money;
import com.kit.hrms.security.AccessScope;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints that exist only in tests, to check shared behaviour before any module has endpoints. */
@TestComponent
@RestController
@RequestMapping("/api/v1/probe")
public class ProbeController {

    private final AccessScope scope;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;

    public ProbeController(AccessScope scope, CurrentUser currentUser, AuditRecorder audit) {
        this.scope = scope;
        this.currentUser = currentUser;
        this.audit = audit;
    }

    @PreAuthorize("hasAuthority('payroll:manage')")
    @GetMapping("/payroll")
    public ApiResponse<String> payroll() {
        return ApiResponse.of("ok");
    }

    @PreAuthorize("hasAnyAuthority('employee:read:all', 'team:read')")
    @GetMapping("/employees/{id}")
    public ApiResponse<UUID> employee(@PathVariable UUID id) {
        scope.requireEmployee(id, Permissions.EMPLOYEE_READ_ALL, Permissions.TEAM_READ);
        return ApiResponse.of(id);
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/employees/{id}/approve")
    @Transactional
    public ApiResponse<UUID> approve(@PathVariable UUID id) {
        scope.requireNotSelf(id);
        audit.record(AuditEntry.business("payroll.probe", "probe", id, id,
                new FieldChange("amount", "100.00", "200.00"), new FieldChange("password", "a", "b")));
        return ApiResponse.of(id);
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/visible")
    public ApiResponse<Set<UUID>> visible() {
        return ApiResponse.of(scope.visibleEmployeeIds(Permissions.EMPLOYEE_READ_ALL).orElse(Set.of()));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/me")
    public ApiResponse<UUID> me() {
        return ApiResponse.of(currentUser.employeeId());
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/money")
    public ApiResponse<Money> money(@RequestBody Money money) {
        return ApiResponse.of(money);
    }
}
