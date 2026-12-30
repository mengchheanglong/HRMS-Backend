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
import com.kit.hrms.modules.auth.service.UserAdministration;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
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

@Tag(name = "auth")
@RestController
@RequestMapping("/api/v1")
public class UserAdministrationController {

    private static final String MANAGE = "hasAuthority('" + Permissions.USER_MANAGE + "')";
    private static final String ASSIGN = "hasAuthority('" + Permissions.ROLE_ASSIGN + "')";

    private final UserAdministration administration;

    public UserAdministrationController(UserAdministration administration) {
        this.administration = administration;
    }

    @GetMapping("/users")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-10 List user accounts")
    public PagedResponse<UserResponse> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) List<UserStatus> status, @RequestParam(required = false) List<String> role,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        var paging = PageQuery.of(page, size, request.getParameterValues("sort"),
                Map.of("username", "username", "lastLoginAt", "lastLoginAt"), Sort.by("username"));
        return PagedResponse.of(administration.list(q, status == null ? List.of() : status,
                role == null ? List.of() : role, paging));
    }

    @PostMapping("/users")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-01 Create a user account")
    public ResponseEntity<ApiResponse<CreateUserResponse>> create(@Valid @RequestBody CreateUserRequest request) {
        CreateUserResponse created = administration.create(request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + created.user().id()))
                .cacheControl(CacheControl.noStore()).body(new ApiResponse<>(created));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-10 Get a user account")
    public ApiResponse<UserResponse> get(@PathVariable UUID id) {
        return new ApiResponse<>(administration.get(id));
    }

    @PutMapping("/users/{id}")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-10 Edit a user account")
    public ApiResponse<UserResponse> update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return new ApiResponse<>(administration.update(id, request));
    }

    @PostMapping("/users/{id}/activate")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-01 Activate a user account")
    public ApiResponse<UserResponse> activate(@PathVariable UUID id) {
        return new ApiResponse<>(administration.activate(id));
    }

    @PostMapping("/users/{id}/deactivate")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-01 Deactivate a user account and revoke its sessions")
    public ApiResponse<UserResponse> deactivate(@PathVariable UUID id) {
        return new ApiResponse<>(administration.deactivate(id));
    }

    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize(MANAGE)
    @Operation(summary = "XR-01 Reset a user's password and revoke its sessions")
    public ResponseEntity<ApiResponse<ResetPasswordResponse>> resetPassword(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ApiResponse<>(administration.resetPassword(id)));
    }

    @PutMapping("/users/{id}/roles")
    @PreAuthorize(ASSIGN)
    @Operation(summary = "XR-02 Replace a user's roles")
    public ApiResponse<UserResponse> replaceRoles(@PathVariable UUID id, @Valid @RequestBody UpdateRolesRequest request) {
        return new ApiResponse<>(administration.replaceRoles(id, request.roles()));
    }

    @GetMapping("/roles")
    @PreAuthorize(ASSIGN)
    @Operation(summary = "XR-02 List roles and their permissions")
    public ApiResponse<List<RoleResponse>> roles() {
        return new ApiResponse<>(administration.roles());
    }
}
