package com.kit.hrms.modules.integration.controller;

import com.kit.hrms.common.response.ApiResponse;
import com.kit.hrms.common.response.PagedResponse;
import com.kit.hrms.common.utils.PageQuery;
import com.kit.hrms.modules.integration.dto.IntegrationAccessLogResponse;
import com.kit.hrms.modules.integration.dto.IntegrationStatusResponse;
import com.kit.hrms.modules.integration.service.IntegrationOperatorService;
import com.kit.hrms.security.Permissions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Operator endpoints for monitoring service API consumers and access logs (IR-HRMS-11). */
@RestController
@RequestMapping("/api/v1/integration")
@Tag(name = "integration")
public class IntegrationOperatorController {

    private static final Map<String, String> ACCESS_LOG_SORTS = Map.of("occurredAt", "occurredAt");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "occurredAt");

    private final IntegrationOperatorService operatorService;

    public IntegrationOperatorController(IntegrationOperatorService operatorService) {
        this.operatorService = operatorService;
    }

    @GetMapping("/status")
    @PreAuthorize("hasAuthority('" + Permissions.INTEGRATION_READ + "')")
    @Operation(summary = "IR-HRMS-11 View service API status per consumer")
    public ApiResponse<IntegrationStatusResponse> getStatus() {
        return ApiResponse.of(operatorService.getStatus());
    }

    @GetMapping("/access-log")
    @PreAuthorize("hasAuthority('" + Permissions.INTEGRATION_READ_LOG + "')")
    @Operation(summary = "IR-HRMS-11 Search service API access log")
    public PagedResponse<IntegrationAccessLogResponse> searchAccessLog(
            @RequestParam(required = false) String correlationId,
            @RequestParam(required = false) String caller,
            @RequestParam(required = false) String operation,
            @RequestParam(required = false) Integer httpStatus,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        Pageable pageable = PageQuery.of(page, size, request.getParameterValues("sort"), ACCESS_LOG_SORTS, DEFAULT_SORT);
        return operatorService.searchAccessLog(correlationId, caller, operation, httpStatus, from, to, pageable);
    }
}
