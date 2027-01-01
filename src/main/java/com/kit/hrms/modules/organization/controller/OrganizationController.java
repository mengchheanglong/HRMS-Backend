package com.kit.hrms.modules.organization.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.modules.organization.dto.DepartmentRequest;
import com.kit.hrms.modules.organization.dto.DepartmentResponse;
import com.kit.hrms.modules.organization.dto.DepartmentUsageResponse;
import com.kit.hrms.modules.organization.dto.EndReportingLineRequest;
import com.kit.hrms.modules.organization.dto.OrganizationTreeNode;
import com.kit.hrms.modules.organization.dto.PositionRequest;
import com.kit.hrms.modules.organization.dto.PositionResponse;
import com.kit.hrms.modules.organization.dto.ReportingLineRequest;
import com.kit.hrms.modules.organization.dto.ReportingLineResponse;
import com.kit.hrms.modules.organization.service.OrganizationService;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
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

/** Units, positions, organization tree and direct reporting lines (HRMS02). */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "organization")
public class OrganizationController {

    private final OrganizationService service;

    public OrganizationController(OrganizationService service) {
        this.service = service;
    }

    @GetMapping("/departments")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "FR-HRMS-02-01 List organizational units")
    public ApiResponse<List<DepartmentResponse>> listDepartments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q) {
        return ApiResponse.of(service.listDepartments(status, q));
    }

    @GetMapping("/organization-tree")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-01 View organizational hierarchy tree")
    public ApiResponse<List<OrganizationTreeNode>> tree() {
        return ApiResponse.of(service.tree());
    }

    @PostMapping("/departments")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-01 Create organizational unit")
    public ResponseEntity<ApiResponse<DepartmentResponse>> createDepartment(@Valid @RequestBody DepartmentRequest req) {
        DepartmentResponse created = service.createDepartment(req);
        return ResponseEntity.created(URI.create("/api/v1/departments/" + created.id())).body(ApiResponse.of(created));
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-01 FR-HRMS-02-02 Update or move organizational unit")
    public ApiResponse<DepartmentResponse> updateDepartment(@PathVariable UUID id,
            @Valid @RequestBody DepartmentRequest req) {
        return ApiResponse.of(service.updateDepartment(id, req));
    }

    @GetMapping("/departments/{id}/usage")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-02 Check what blocks unit deactivation")
    public ApiResponse<DepartmentUsageResponse> departmentUsage(@PathVariable UUID id) {
        return ApiResponse.of(service.departmentUsage(id));
    }

    @PostMapping("/departments/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-02 Deactivate unused organizational unit")
    public ApiResponse<DepartmentResponse> deactivateDepartment(@PathVariable UUID id) {
        return ApiResponse.of(service.deactivateDepartment(id));
    }

    @PostMapping("/departments/{id}/activate")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-01 Activate organizational unit")
    public ApiResponse<DepartmentResponse> activateDepartment(@PathVariable UUID id) {
        return ApiResponse.of(service.activateDepartment(id));
    }

    @GetMapping("/positions")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "FR-HRMS-02-03 List positions")
    public ApiResponse<List<PositionResponse>> listPositions(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q) {
        return ApiResponse.of(service.listPositions(status, q));
    }

    @PostMapping("/positions")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-03 Create position")
    public ResponseEntity<ApiResponse<PositionResponse>> createPosition(@Valid @RequestBody PositionRequest req) {
        PositionResponse created = service.createPosition(req);
        return ResponseEntity.created(URI.create("/api/v1/positions/" + created.id())).body(ApiResponse.of(created));
    }

    @PutMapping("/positions/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-03 Update position")
    public ApiResponse<PositionResponse> updatePosition(@PathVariable UUID id,
            @Valid @RequestBody PositionRequest req) {
        return ApiResponse.of(service.updatePosition(id, req));
    }

    @PostMapping("/positions/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-03 Deactivate unused position")
    public ApiResponse<PositionResponse> deactivatePosition(@PathVariable UUID id) {
        return ApiResponse.of(service.deactivatePosition(id));
    }

    @PostMapping("/positions/{id}/activate")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-03 Activate position")
    public ApiResponse<PositionResponse> activatePosition(@PathVariable UUID id) {
        return ApiResponse.of(service.activatePosition(id));
    }

    @GetMapping("/reporting-lines")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-04 List direct reporting lines")
    public ApiResponse<List<ReportingLineResponse>> listReportingLines(
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID supervisorEmployeeId,
            @RequestParam(defaultValue = "false") boolean includeEnded) {
        return ApiResponse.of(service.listReportingLines(employeeId, supervisorEmployeeId, includeEnded));
    }

    @PostMapping("/reporting-lines")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-04 FR-HRMS-02-05 Assign or replace direct supervisor")
    public ResponseEntity<ApiResponse<ReportingLineResponse>> assignReportingLine(
            @Valid @RequestBody ReportingLineRequest req) {
        ReportingLineResponse created = service.assignReportingLine(req);
        return ResponseEntity.created(URI.create("/api/v1/reporting-lines/" + created.id()))
                .body(ApiResponse.of(created));
    }

    @PostMapping("/reporting-lines/{id}/end")
    @PreAuthorize("hasAuthority('" + Permissions.ORGANIZATION_WRITE + "')")
    @Operation(summary = "FR-HRMS-02-04 FR-HRMS-02-05 End a reporting line")
    public ApiResponse<ReportingLineResponse> endReportingLine(@PathVariable UUID id,
            @Valid @RequestBody EndReportingLineRequest req) {
        return ApiResponse.of(service.endReportingLine(id, req));
    }
}
