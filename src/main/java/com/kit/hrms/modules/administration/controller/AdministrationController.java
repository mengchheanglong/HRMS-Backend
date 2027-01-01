package com.kit.hrms.modules.administration.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.utils.PageQuery;
import com.kit.hrms.modules.administration.dto.AuditEventResponse;
import com.kit.hrms.modules.administration.dto.SettingResponse;
import com.kit.hrms.modules.administration.dto.UpdateSettingRequest;
import com.kit.hrms.modules.administration.service.AuditLogService;
import com.kit.hrms.modules.administration.service.SettingsService;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Policy settings and read-only audit log endpoints (XR-HRMS-07, XR-HRMS-09). */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "administration")
public class AdministrationController {

    private static final Map<String, String> AUDIT_SORTS = Map.of("occurredAt", "occurredAt");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "occurredAt");

    private final SettingsService settingsService;
    private final AuditLogService auditLogService;

    public AdministrationController(SettingsService settingsService, AuditLogService auditLogService) {
        this.settingsService = settingsService;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyAuthority('" + Permissions.SETTING_SYSTEM + "', '" + Permissions.SETTING_HR + "', '"
            + Permissions.SETTING_PAYROLL + "')")
    @Operation(summary = "XR-HRMS-09 List policy settings in caller's categories")
    public ApiResponse<List<SettingResponse>> listSettings() {
        return ApiResponse.of(settingsService.list());
    }

    @PutMapping("/settings/{key}")
    @PreAuthorize("hasAnyAuthority('" + Permissions.SETTING_SYSTEM + "', '" + Permissions.SETTING_HR + "', '"
            + Permissions.SETTING_PAYROLL + "')")
    @Operation(summary = "XR-HRMS-09 Update one policy setting")
    public ApiResponse<SettingResponse> updateSetting(
            @PathVariable String key,
            @Valid @RequestBody UpdateSettingRequest request) {
        return ApiResponse.of(settingsService.update(key, request));
    }

    @GetMapping("/audit-events")
    @PreAuthorize("hasAnyAuthority('" + Permissions.AUDIT_READ_BUSINESS + "', '" + Permissions.AUDIT_READ_TECHNICAL + "')")
    @Operation(summary = "XR-HRMS-07 Search audit events in caller's category")
    public PagedResponse<AuditEventResponse> searchAuditEvents(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) UUID actorUserId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String recordType,
            @RequestParam(required = false) UUID recordId,
            @RequestParam(required = false) UUID subjectEmployeeId,
            @RequestParam(required = false) String correlationId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        Pageable pageable = PageQuery.of(page, size, request.getParameterValues("sort"), AUDIT_SORTS, DEFAULT_SORT);
        return auditLogService.search(from, to, actorUserId, action, recordType, recordId, subjectEmployeeId,
                correlationId, pageable);
    }

    @GetMapping("/audit-events/{id}")
    @PreAuthorize("hasAnyAuthority('" + Permissions.AUDIT_READ_BUSINESS + "', '" + Permissions.AUDIT_READ_TECHNICAL + "')")
    @Operation(summary = "XR-HRMS-07 View one audit event detail")
    public ApiResponse<AuditEventResponse> getAuditEvent(@PathVariable UUID id) {
        return ApiResponse.of(auditLogService.get(id));
    }
}
