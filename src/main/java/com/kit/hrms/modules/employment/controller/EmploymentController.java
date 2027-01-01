package com.kit.hrms.modules.employment.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.utils.PageQuery;
import com.kit.hrms.modules.employee.api.EmployeeStatus;
import com.kit.hrms.modules.employment.api.AppointmentState;
import com.kit.hrms.modules.employment.dto.AppointmentRequest;
import com.kit.hrms.modules.employment.dto.AppointmentResponse;
import com.kit.hrms.modules.employment.dto.StatusChangePreview;
import com.kit.hrms.modules.employment.dto.StatusChangePreview.OpenMatterItem;
import com.kit.hrms.modules.employment.dto.StatusChangeRequest;
import com.kit.hrms.modules.employment.service.EmploymentService;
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

/** Appointments and employment status changes (HRMS03). */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "employment")
public class EmploymentController {

    private static final Map<String, String> SORTS = Map.of("startDate", "startDate");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "startDate");

    private final EmploymentService service;

    public EmploymentController(EmploymentService service) {
        this.service = service;
    }

    @GetMapping("/appointments")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-01 List appointments")
    public PagedResponse<AppointmentResponse> list(
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID positionId,
            @RequestParam(required = false) AppointmentState state,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        Pageable pageable = PageQuery.of(page, size, request.getParameterValues("sort"), SORTS, DEFAULT_SORT);
        return service.list(employeeId, departmentId, positionId, state, pageable);
    }

    @GetMapping("/appointments/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-01 View appointment detail")
    public ApiResponse<AppointmentResponse> get(@PathVariable UUID id) {
        return ApiResponse.of(service.get(id));
    }

    @PostMapping("/appointments")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-01 Record planned appointment")
    public ResponseEntity<ApiResponse<AppointmentResponse>> create(@Valid @RequestBody AppointmentRequest req) {
        AppointmentResponse created = service.create(req);
        return ResponseEntity.created(URI.create("/api/v1/appointments/" + created.id())).body(ApiResponse.of(created));
    }

    @PutMapping("/appointments/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-01 Update planned or correct current appointment")
    public ApiResponse<AppointmentResponse> update(@PathVariable UUID id, @Valid @RequestBody AppointmentRequest req) {
        return ApiResponse.of(service.update(id, req));
    }

    @PostMapping("/appointments/{id}/cancel")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-01 Cancel planned appointment")
    public ApiResponse<AppointmentResponse> cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest req) {
        return ApiResponse.of(service.cancel(id, req.reason()));
    }

    @PostMapping("/appointments/{id}/apply")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-02 FR-HRMS-03-03 Apply planned appointment (registers draft or moves employee)")
    public ApiResponse<AppointmentResponse> apply(@PathVariable UUID id) {
        return ApiResponse.of(service.apply(id));
    }

    @GetMapping("/employees/{id}/status-changes/preview")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-04 FR-HRMS-03-05 Preview consequences of employment status change")
    public ApiResponse<StatusChangePreview> previewStatusChange(
            @PathVariable UUID id,
            @RequestParam EmployeeStatus status) {
        return ApiResponse.of(service.previewStatusChange(id, status));
    }

    @PostMapping("/employees/{id}/status-changes")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-04 Apply employment status change")
    public ApiResponse<Map<String, Object>> applyStatusChange(
            @PathVariable UUID id,
            @Valid @RequestBody StatusChangeRequest req) {
        return ApiResponse.of(service.applyStatusChange(id, req));
    }

    @GetMapping("/employees/{id}/open-matters")
    @PreAuthorize("hasAuthority('" + Permissions.EMPLOYMENT_WRITE + "')")
    @Operation(summary = "FR-HRMS-03-05 List open matters for an employee")
    public ApiResponse<List<OpenMatterItem>> openMatters(@PathVariable UUID id) {
        return ApiResponse.of(service.openMatters(id));
    }

    public record CancelRequest(@NotBlank @Size(max = 500) String reason) {
    }
}
