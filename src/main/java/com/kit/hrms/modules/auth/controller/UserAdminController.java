package com.kit.hrms.modules.auth.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.utils.PageQuery;
import com.kit.hrms.modules.auth.dto.CreateUserRequest;
import com.kit.hrms.modules.auth.dto.CreateUserResponse;
import com.kit.hrms.modules.auth.dto.ResetPasswordResponse;
import com.kit.hrms.modules.auth.dto.RoleResponse;
import com.kit.hrms.modules.auth.dto.UpdateRolesRequest;
import com.kit.hrms.modules.auth.dto.UpdateUserRequest;
import com.kit.hrms.modules.auth.dto.UserResponse;
import com.kit.hrms.modules.auth.entity.UserStatus;
import com.kit.hrms.modules.auth.service.UserAdminService;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** User account and role management endpoints (XR-HRMS-01, 02, 10). */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "auth")
public class UserAdminController {

    private static final Map<String, String> USER_SORTS = Map.of(
            "username", "username",
            "lastLoginAt", "lastLoginAt");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "username");

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-10 List user accounts")
    public PagedResponse<UserResponse> listUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        Pageable pageable = PageQuery.of(page, size, request.getParameterValues("sort"), USER_SORTS, DEFAULT_SORT);
        return userAdminService.list(q, status, role, pageable);
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-01 Create a user account with a temporary password")
    public ResponseEntity<ApiResponse<CreateUserResponse>> createUser(@Valid @RequestBody CreateUserRequest request) {
        CreateUserResponse created = userAdminService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + created.user().id()))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.of(created));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-10 View user account detail")
    public ApiResponse<UserResponse> getUser(@PathVariable UUID id) {
        return ApiResponse.of(userAdminService.get(id));
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-10 Update user account details or employee link")
    public ApiResponse<UserResponse> updateUser(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return ApiResponse.of(userAdminService.update(id, request));
    }

    @PostMapping("/users/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-01 Deactivate user account and revoke sessions")
    public ApiResponse<UserResponse> deactivate(@PathVariable UUID id) {
        return ApiResponse.of(userAdminService.deactivate(id));
    }

    @PostMapping("/users/{id}/activate")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-01 Activate user account")
    public ApiResponse<UserResponse> activate(@PathVariable UUID id) {
        return ApiResponse.of(userAdminService.activate(id));
    }

    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize("hasAuthority('" + Permissions.USER_MANAGE + "')")
    @Operation(summary = "XR-HRMS-01 Reset user password and issue temporary password")
    public ResponseEntity<ApiResponse<ResetPasswordResponse>> resetPassword(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.of(userAdminService.resetPassword(id)));
    }

    @PutMapping("/users/{id}/roles")
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_ASSIGN + "')")
    @Operation(summary = "XR-HRMS-02 Replace user roles")
    public ApiResponse<UserResponse> updateRoles(@PathVariable UUID id, @Valid @RequestBody UpdateRolesRequest request) {
        return ApiResponse.of(userAdminService.updateRoles(id, request));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('" + Permissions.ROLE_ASSIGN + "')")
    @Operation(summary = "XR-HRMS-02 List predefined roles and permissions")
    public ApiResponse<List<RoleResponse>> listRoles() {
        return ApiResponse.of(userAdminService.listRoles());
    }
}
