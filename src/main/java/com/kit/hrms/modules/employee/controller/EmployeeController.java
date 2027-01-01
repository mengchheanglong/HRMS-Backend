package com.kit.hrms.modules.employee.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.EmployeeSummary;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.utils.PageQuery;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employee.api.RecordState;
import com.kit.hrms.modules.employee.dto.CreateEmployeeRequest;
import com.kit.hrms.modules.employee.dto.DuplicateCheckRequest;
import com.kit.hrms.modules.employee.dto.DuplicateCheckRequest.DuplicateCheckResponse;
import com.kit.hrms.modules.employee.dto.EmployeeResponse;
import com.kit.hrms.modules.employee.dto.HistoryEntry;
import com.kit.hrms.modules.employee.dto.PrivateProfileDto;
import com.kit.hrms.modules.employee.dto.UpdateEmployeeRequest;
import com.kit.hrms.modules.employee.service.EmployeeService;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

/** Employee information, private profile, duplicate check and history (HRMS01). */
@RestController
@RequestMapping("/api/v1/employees")
@Tag(name = "employee")
public class EmployeeController {

    private static final Map<String, String> SORTS = Map.of(
            "fullName", "fullName",
            "staffNo", "staffNo");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.ASC, "fullName");

    private final EmployeeService service;

    public EmployeeController(EmployeeService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_READ_ALL + "')")
    @Operation(summary = "FR-HRMS-01-05 Search employees")
    public PagedResponse<EmployeeResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(required = false) RecordState recordState,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        Pageable pageable = PageQuery.of(page, size, request.getParameterValues("sort"), SORTS, DEFAULT_SORT);
        return service.list(q, departmentId, status, recordState, pageable);
    }

    @GetMapping("/lookup")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_LOOKUP + "')")
    @Operation(summary = "FR-HRMS-01-05 Employee lookup for pickers")
    public ApiResponse<List<EmployeeSummary>> lookup(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.of(service.lookup(q, departmentId, status, size));
    }

    @PostMapping("/duplicate-check")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_WRITE + "')")
    @Operation(summary = "FR-HRMS-01-02 Check for duplicate staff number, name, or work email")
    public ApiResponse<DuplicateCheckResponse> duplicateCheck(@RequestBody DuplicateCheckRequest request) {
        return ApiResponse.of(service.duplicateCheck(request, null));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_WRITE + "')")
    @Operation(summary = "FR-HRMS-01-01 Create draft employee record")
    public ResponseEntity<ApiResponse<EmployeeResponse>> create(@Valid @RequestBody CreateEmployeeRequest request) {
        EmployeeResponse created = service.createDraft(request);
        return ResponseEntity.created(URI.create("/api/v1/employees/" + created.id())).body(ApiResponse.of(created));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_READ_ALL + "')")
    @Operation(summary = "FR-HRMS-01-03 View employee work profile")
    public ApiResponse<EmployeeResponse> get(@PathVariable UUID id) {
        return ApiResponse.of(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_WRITE + "')")
    @Operation(summary = "FR-HRMS-01-03 Update employee work fields")
    public ApiResponse<EmployeeResponse> update(@PathVariable UUID id,
            @Valid @RequestBody UpdateEmployeeRequest request) {
        return ApiResponse.of(service.update(id, request));
    }

    @PostMapping("/{id}/discard")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_WRITE + "')")
    @Operation(summary = "FR-HRMS-01-01 Discard unused draft employee")
    public ApiResponse<EmployeeResponse> discard(@PathVariable UUID id, @Valid @RequestBody DiscardRequest request) {
        return ApiResponse.of(service.discard(id, request.reason()));
    }

    @GetMapping("/{id}/private-profile")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_RESTRICTED + "')")
    @Operation(summary = "FR-HRMS-01-04 View restricted private profile")
    public ApiResponse<PrivateProfileDto> getPrivateProfile(@PathVariable UUID id) {
        return ApiResponse.of(service.getPrivateProfile(id));
    }

    @PutMapping("/{id}/private-profile")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_RESTRICTED + "')")
    @Operation(summary = "FR-HRMS-01-04 Update restricted private profile")
    public ApiResponse<PrivateProfileDto> updatePrivateProfile(@PathVariable UUID id,
            @Valid @RequestBody PrivateProfileDto request) {
        return ApiResponse.of(service.updatePrivateProfile(id, request));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYEE_READ_ALL + "')")
    @Operation(summary = "FR-HRMS-01-05 View employee field, appointment, status, and reporting-line history")
    public ApiResponse<List<HistoryEntry>> history(@PathVariable UUID id) {
        return ApiResponse.of(service.history(id));
    }

    public record DiscardRequest(@NotBlank @Size(max = 500) String reason) {
    }
}
